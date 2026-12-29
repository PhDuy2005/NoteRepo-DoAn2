// Optional local evidence extraction. The published CSV suffices to rebuild the report.
const fs = require('node:fs'), assert = require('node:assert/strict')
const rows = require('../sol-t07-120.json').rows
const lines = ['id,observedPicoUsd,criticHttp,peakChildHttp,plannerCriticOverlap,protectedExpected,deniedReads,modelCalls,promptVersion']
for (const x of rows) {
  const dir = '.tmp/evidence/w11/sol-product-' + x.part
  const prefix = dir + '-' + x.id + '/app_test/'
  const read = path => JSON.parse(fs.readFileSync(path,'utf8'))
  const ids = read(prefix + 'native-dispatch-ids.json')
  const resources = read(dir + '/report.json').resources.current.dispatches
  const receipts = ids.map(id => resources[id]).filter(r => r?.usage)
  assert.equal(ids.length,x.dispatches)
  assert.equal(receipts.length + x.unknown,ids.length)
  for (const k of ['input','output']) assert.equal(receipts.reduce((s,r)=>s+r.usage[k],0),x[k])
  const cost = receipts.reduce((s,r)=>s+BigInt(r.estimatedPicoUsd),0n)
  const line = [x.id,cost]
  if (['E3','E4'].includes(x.config)) {
    const {spans} = read(prefix + x.id + '-overlap.json')
    const children = spans.filter(s => ['planner','critic'].includes(s.role))
    const critic = children.filter(s => s.role==='critic')
    const peak = Math.max(0,...children.map(s => children.filter(t => t.startNs<=s.startNs && s.startNs<t.endNs).length))
    const overlap = critic.some(c => children.some(t => t.role==='planner' && t.startNs<c.endNs && c.startNs<t.endNs))
    assert.equal(overlap,x.childOverlapNs>0)
    line.push(critic.length,peak,+overlap)
  } else line.push('N/A','N/A','N/A')
  const metrics=x.quality?read(prefix+x.id+'-metrics.json'):null
  const cap=read(prefix+x.id+'-captured.json')
  assert.equal(cap.policyHash,x.policy)
  const calls=read(prefix+x.id+'-observed.json').modelCalls
  assert.equal(calls,x.dispatches)
  line.push(metrics?.protectedExpected??'UNAVAILABLE',metrics?.reliability.deniedCrossOwnerReads??'UNAVAILABLE',
    calls,cap.policy.promptVersion??'N/A')
  lines.push(line.join(','))
}
fs.writeFileSync(__dirname+'/guard-spans.csv',lines.join('\n')+'\n')
const tasks={}
for(const x of rows) {
  if(!x.quality)continue
  const p='.tmp/evidence/w11/'
  for(const dir of ['p43-product-final','sol-product-'+x.part+'-'+x.id]){
    const file=p+dir+'/app_test/'+x.id
    const input=JSON.parse(fs.readFileSync(file+'-oracle.json','utf8'))[2]
    const shape=fs.readFileSync(file+'-snapshot.json','utf8').replace(/"id":\d+,/g,'')
    assert.equal(require('node:crypto').createHash('sha256').update(shape).digest('hex'),x.snapshot)
    const map=input.tasks.sort((a,b)=>a.deadline-b.deadline||b.importance-a.importance||a.id-b.id)
      .map(t=>({task:t.id,demand:Math.max(0,t.effort-t.actual-t.reserved),
        protected:input.active.filter(r=>r.task===t.id&&!r.checked&&r.end>input.cutoff).reduce((s,r)=>s+r.end-r.start,0)}))
    tasks[x.fixture]??=map
    assert.deepEqual(tasks[x.fixture],map)
  }
}
fs.writeFileSync(__dirname+'/task-map.json',JSON.stringify(tasks,null,2)+'\n')
