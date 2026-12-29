const fs=require('node:fs'),assert=require('node:assert/strict'),crypto=require('node:crypto')
const read=f=>fs.readFileSync(__dirname+'/'+f,'utf8').replace(/\r\n/g,'\n')
function table(name) {
  const [header,...lines]=read(name+'.csv').trim().split('\n')
  const keys=header.split(',')
  return lines.map(line=>{
    const v=line.match(/"(?:[^"]|"")*"|[^,"]+/g)
    assert.equal(v.length,keys.length)
    return Object.fromEntries(keys.map((k,i)=>[k,Number.isFinite(+v[i])?+v[i]:v[i]]))
  })
}
for(const line of read('../p43-product/SHA256SUMS').trim().split('\n')){
  const [digest,file]=line.split(/\s+/)
  assert.equal(crypto.createHash('sha256').update(read('../p43-product/'+file)).digest('hex'),digest,file)
}
const cells=table('cells'),stats=table('metrics'),pairs=table('deltas'),tasks=table('tasks')
const sum=(a,k)=>a.reduce((s,x)=>s+x[k],0)
const l=require('../sol-t07-120.json'),o=require('../p43-product/summary.json')
assert.equal(cells.length,240);assert.equal(tasks.length,1856)
for(const group of ['live','offline']){
  const live=group==='live',r=cells.filter(x=>x.group===group),m=stats.filter(x=>x.group===group)
  assert.equal(r.length,120);assert.equal(new Set(r.map(x=>x.id)).size,120)
  assert.equal(new Set(r.map(x=>[x.config,x.fixture,x.rep].join('/'))).size,120)
  assert.equal(m.length,5)
  for(const [key,expected] of Object.entries(live?
    {success:109,partial:7,fallback:4,junitPass:117,tracePass:113,qualityN:117,allocated:55530,demand:57630,http:645,missing:2,input:524895,output:35711}:
    {success:120,partial:0,fallback:0,junitPass:120,tracePass:120,qualityN:120,allocated:55800,demand:57900,http:384,missing:0,input:3072,output:1152})){
    assert.equal(sum(m,key),expected,key)
  }
  const d=pairs.filter(x=>x.group===group)
  assert.equal(d.length,120);assert.equal(d.filter(x=>x.status==='ACCOUNT_CHANGE').length,live?2:0)
  assert.equal(d.filter(x=>x.status==='MISSING_QUALITY').length,live?3:0)
  assert.equal(d.filter(x=>x.pair==='E4-E3'&&x.deltaMs<0).length,live?14:24)
  assert.equal(r.filter(x=>x.cohort==='PERF-01').length,12)
  assert.equal(r.filter(x=>x.cohort==='experimental').length,3)
  assert(r.every(x=>x.ms<=60000&&x.queue+x.compute<=55000))
  for(const x of r){
    const t=tasks.filter(y=>y.id===x.id&&y.group===group)
    if(x.demand==='UNAVAILABLE'){assert.equal(t.length,0);continue}
    for(const key of ['allocated','demand','mutable','unmet','sessions'])assert.equal(sum(t,key),x[key])
    assert(t.every(y=>y.allocated===y.mutable+y.protected&&y.demand===y.allocated+y.unmet))
  }
  if(live){
    assert.equal(sum(r,'http'),l.summary.dispatches)
    assert.equal(Math.round(sum(m.filter(x=>x.config!=='E0'),'estimatedObservedUSD')*1e6),2981585)
    for(const [id,ref] of Object.entries(l.byAccount)){
      const a=r.filter(x=>x.account===id)
      assert.equal(a.length,ref.n);assert.equal(sum(a,'http'),ref.dispatches)
      assert.equal(sum(a,'missing'),ref.unknown)
    }
  }else for(const x of table('latency').filter(x=>x.group===group&&x.metric==='ms')){
    for(const k of ['p50','p95','max'])assert(Math.abs(x[k]-o.byConfiguration[x.config].M4.elapsedMs[k])<1e-5)
  }
}
for(const name of ['latency','outcomes','paired']){
  const buf=fs.readFileSync(__dirname+'/'+name+'.png')
  assert.equal(buf.readUInt32BE(16),2400);assert.equal(buf.readUInt32BE(20),1320)
  assert(!/NaN|undefined/.test(read(name+'.svg')))
}
for(const [,ref] of read('README.md').matchAll(/\]\(([^)]+)\)/g)){
  assert(fs.existsSync(__dirname+'/'+ref.split('#')[0]),ref)
}
console.log('PASS: 240 cells, 1856 task rows, 240 pair slots, 3 SVG/PNG figures, source totals and links')
