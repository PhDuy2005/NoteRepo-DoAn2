// Run with Node.js 22. Reads only versioned evidence. No application or model calls.
const fs=require('node:fs'), assert=require('node:assert/strict')
const read=f=>fs.readFileSync(__dirname+'/'+f,'utf8').replace(/\r\n/g,'\n').trim()
const jsonl=f=>read('../p43-product/'+f+'.jsonl').split('\n').map(JSON.parse)
const live=require('../sol-t07-120.json').rows, offline=jsonl('run-ledger')
const archived=require('../p43-product/summary.json').byConfiguration
const pairs=jsonl('paired-deltas')
const checks=new Map([...read('../p43-product/checks.csv').matchAll(/W11ComparativeTest","([^"]+)","([^"]+)"/g)].map(m=>m.slice(1)))
const extra=new Map(read('guard-spans.csv').split('\n').slice(1).map(l=>{const [id,...v]=l.split(',');return [id,v.map(x=>Number.isFinite(+x)?+x:x)]}))
const NA='N/A', U='UNAVAILABLE', configs=['E0','E1','E2','E3','E4']
const sum=(r,f)=>r.reduce((n,x)=>n+f(x),0)
const count=(r,f)=>r.filter(f).length
const round=x=>Math.round(x*1e6)/1e6
const ratio=(a,b)=>b?round(a/b):NA
function quantile(values,p) {
  if(!values.length)return U
  const a=[...values].sort((a,b)=>a-b),i=p*(a.length-1)
  return round(a[Math.floor(i)]+(i%1)*(a[Math.ceil(i)]-a[Math.floor(i)]))
}
function csv(name,rows) {
  const cols=Object.keys(rows[0])
  const cell=x=>{
    if(x==null || Number.isNaN(x))return U
    const s=typeof x==='object'?JSON.stringify(x):String(x)
    return /[",\n]/.test(s)?'"'+s.replaceAll('"','""')+'"':s
  }
  fs.writeFileSync(__dirname+'/'+name+'.csv',[cols.join(','),...rows.map(r=>cols.map(k=>cell(r[k])).join(','))].join('\n')+'\n')
}
const cells=[],stats=[],timing=[],deltas=[],paired=[]
assert.equal(checks.size,120);assert.equal(extra.size,120);assert.equal(pairs.length,120)
assert.deepEqual(live.map(x=>x.id),offline.map(x=>x.id))
for(const group of ['live','offline']){
  const sol=group==='live'
  const r=offline.map((o,i)=>{
    const l=live[i], t=o.terminal, [cost,critic,peak,overlap,expected,denied,calls,prompt]=extra.get(l.id)
    assert.equal(o.snapshotShape,l.snapshot);assert.deepEqual(o.oracle.broken,[])
    assert.equal(o.status,checks.get(o.id))
    const q=sol?l.quality:o.quality,config=o.configuration, multi=['E3','E4'].includes(config)
    const trace=sol?l.trace:o.receiptTrace, outcome=sol?l.outcome:t.outcome
    const actual=sol?l.actual:t.actualStrategy, requested=sol?l.requested:o.requestedStrategy
    const full=config!=='E0'&&outcome==='SUCCESS'&&actual===requested&&trace==='PASS'&&!!q
    const input=sol?l.input:o.usage.inputTokens,output=sol?l.output:o.usage.outputTokens
    const missing=sol?l.unknown:o.usage.modelHttpCalls-o.usage.responsesWithUsage
    const queue=sol?l.queueMs:o.latency.queueMs,compute=sol?l.computeMs:o.latency.computeMs
    const ms=sol?l.ms:o.latency.elapsedMs,ui=sol?l.renderMs:o.browser?.renderMs
    const vector=sol?l.oracle:o.oracle.vector
    if(q){assert.deepEqual(vector,q.priorityVector);assert.deepEqual(vector,q.baselineVector)
      assert.equal(q.demandMinutes,q.allocatedMinutes+q.unmetMinutes)
      assert.equal(q.sessionCount,Object.values(q.mutableSessionsByTask).reduce((s,n)=>s+n,0))}
    const c12=o.fixture==='C12'
    if(c12)assert(ui>0&&ui<=60000&&(sol?l.uiMatchesApi&&l.browser.clicked:o.browser.validDraft&&o.browser.uiMatchesApi))
    return {group,id:o.id,fixture:o.fixture,rep:o.repetition,config,account:sol?l.account:NA,
      model:config==='E0'?NA:sol?'cx/gpt-6.2-sol':'fixture-model',requested,actual,outcome,
      termination:sol?l.termination:t.termination,junit:sol?l.junit:checks.get(o.id),trace,
      run:sol?l.run:o.runId,draft:sol?l.draft:o.revisionId,shape:o.snapshotShape,
      oracle:'PASS',first:sol?l.first:o.firstCandidate,full:config==='E0'?NA:+full,
      protectedKept:sol?l.protectedPreserved:o.protectedPreserved,protectedExpected:sol?expected:o.protectedExpected,
      deniedReads:sol?denied:o.reliability.deniedCrossOwnerReads,promptVersion:sol?prompt:o.policy.promptVersion??NA,
      demand:q?.demandMinutes,allocated:q?.allocatedMinutes,unmet:q?.unmetMinutes,capacity:q?.freeCapacityMinutes,
      protectedMin:q?.protectedCoverageMinutes,mutable:q?.mutableMinutes,preferred:q?q.preferredMutableMinutes??NA:null,
      sessions:q?.sessionCount,byTask:q?.mutableSessionsByTask,vector,baseline:q?.baselineVector,pq:q?'EQUAL_BASELINE':U,
      queue,compute,postCompute:round(ms-queue-compute),ms,ui:c12?ui:NA,cohort:c12?(config==='E3'?'experimental':'PERF-01'):NA,
      calls:sol?calls:t.modelCalls,http:sol?l.dispatches:o.usage.modelHttpCalls,tools:sol?l.toolCalls:t.toolCalls,
      delegations:sol?l.delegations:t.delegations,repairs:sol?l.repairs:t.repairs,
      criticSeen:multi?+(sol?critic>0:o.pairedBatches>0):NA,overlap:multi?(sol?overlap:+(o.overlapNs>0)):NA,
      peakHttp:multi?(sol?peak:o.peakConcurrentChildTransports):NA,
      input,output,tokensObserved:input+output,missing,usdObserved:!sol||config==='E0'?NA:missing?U:cost/1e12,
      mutablePer1k:full&&!missing?ratio(1000*q.mutableMinutes,input+output):full?U:NA,
      stale:sol?l.stale:o.reliability.stalePublications,duplicates:sol?l.duplicates:o.reliability.duplicateActive}
  })
  const byId=new Map(r.map(x=>[x.id,x]))
  assert.equal(byId.size,120);cells.push(...r)
  function distribution(config,metric,values){
    timing.push({group,config,metric,n:values.length,p50:quantile(values,.5),p95:quantile(values,.95),max:Math.max(...values)})
  }
  for(const c of configs){
    const a=r.filter(x=>x.config===c),q=a.filter(x=>x.demand!=null),full=q.filter(x=>x.full===1)
    const pref=q.filter(x=>Number.isFinite(x.preferred)),eff=full.filter(x=>!x.missing),multi=['E3','E4'].includes(c)
    const s=(k,b=a)=>sum(b,x=>x[k]),n=(k,v)=>count(a,x=>x[k]===v)
    assert.equal(a.length,24)
    const rec={group,config:c,n:a.length,oraclePass:n('oracle','PASS'),protectedKept:s('protectedKept',q),
      protectedExpected:s('protectedExpected',q),firstValid:n('first','VALID'),firstUnknown:n('first',U),
      qualityN:q.length,demand:s('demand',q),allocated:s('allocated',q),dc:ratio(s('allocated',q),s('demand',q)),
      unmet:s('unmet',q),capacity:s('capacity',q),mutable:s('mutable',q),protectedMin:s('protectedMin',q),
      fullDemand:s('demand',full),fullAllocated:s('allocated',full),fullDC:ratio(s('allocated',full),s('demand',full)),
      pqEqual:q.length,preferred:s('preferred',pref),eligiblePPM:s('mutable',pref),ppm:ratio(s('preferred',pref),s('mutable',pref)),
      sessions:s('sessions',q),meanMin:ratio(s('mutable',q),s('sessions',q)),
      sessionsPerTask:ratio(s('sessions',q),sum(q,x=>Object.keys(x.byTask).length)),
      success:n('outcome','SUCCESS'),partial:n('outcome','PARTIAL'),fallback:n('outcome','FALLBACK'),
      failed:n('outcome','FAILED'),staleOutcome:n('outcome','STALE'),full:c==='E0'?NA:full.length,
      junitPass:n('junit','PASS'),junitFail:n('junit','FAIL'),tracePass:n('trace','PASS'),
      calls:s('calls'),http:s('http'),tools:s('tools'),delegations:s('delegations'),repairs:s('repairs'),
      critic:multi?s('criticSeen'):NA,overlap:multi?s('overlap'):NA,peakHttp:multi?Math.max(...a.map(x=>x.peakHttp)):NA,
      input:s('input'),output:s('output'),tokens:s('tokensObserved'),missing:s('missing'),runsMissing:count(a,x=>x.missing>0),
      estimatedObservedUSD:sol&&c!=='E0'?round(s('usdObserved',a.filter(x=>Number.isFinite(x.usdObserved)))):NA,
      mutablePer1k:ratio(1000*s('mutable',eff),s('tokensObserved',eff)),
      dbN:q.length,stale:s('stale',q),duplicates:s('duplicates',q),deniedReads:s('deniedReads',q)}
    assert.equal(rec.success+rec.partial+rec.fallback+rec.failed+rec.staleOutcome,24)
    if(!sol){const ref=archived[c];assert.equal(rec.tokens,ref.M5.totalTokens);assert.equal(rec.allocated,ref.M2.demandCoverage.numerator)}
    stats.push(rec)
    for(const key of ['queue','compute','postCompute','ms'])distribution(c,key,a.map(x=>x[key]))
  }
  for(const cohort of ['PERF-01','experimental'])distribution(cohort,'ui',r.filter(x=>x.cohort===cohort).map(x=>x.ui))
  for(const p of pairs){
    const a=byId.get(p.id),b=byId.get(p.baseline)
    assert.equal(a.shape,b.shape);assert.equal(a.fixture,b.fixture);assert.equal(a.rep,b.rep)
    const ok=a.account===b.account,quality=ok&&a.allocated!=null&&b.allocated!=null
    const deltaMs=ok?round(a.ms-b.ms):null,deltaMin=quality?a.allocated-b.allocated:null
    if(!sol){assert(Math.abs(p.deltaMs-deltaMs)<1e-5);assert.equal(p.deltaAllocatedMinutes,deltaMin)}
    deltas.push({group,id:a.id,baseline:b.id,pair:a.config+'-'+b.config,account:a.account,baseAccount:b.account,
      status:!ok?'ACCOUNT_CHANGE':!quality?'MISSING_QUALITY':'PAIRED',deltaMs,deltaMin,
      deltaTokens:ok&&!a.missing&&!b.missing?a.tokensObserved-b.tokensObserved:null})
  }
  for(const pair of ['E1-E0','E2-E0','E3-E0','E4-E0','E4-E3']){
    const d=deltas.filter(x=>x.group===group&&x.pair===pair);assert.equal(d.length,24)
    const vals=k=>d.map(x=>x[k]).filter(Number.isFinite)
    paired.push({group,pair,planned:24,nMs:vals('deltaMs').length,p50Ms:quantile(vals('deltaMs'),.5),
      p95Ms:quantile(vals('deltaMs'),.95),nMin:vals('deltaMin').length,p50Min:quantile(vals('deltaMin'),.5),
      nTokens:vals('deltaTokens').length,p50Tokens:quantile(vals('deltaTokens'),.5)})
  }
}
const tasks=cells.filter(x=>x.demand!=null).flatMap(x=>{
  const map=require('./task-map.json')[x.fixture]
  assert.equal(map.length,x.vector.length)
  assert.equal(sum(map,t=>t.demand),x.demand)
  assert.equal(sum(map,t=>t.protected),x.protectedMin)
  return map.map((t,i)=>({group:x.group,id:x.id,priority:i+1,...t,allocated:x.vector[i],
    mutable:x.vector[i]-t.protected,unmet:t.demand-x.vector[i],sessions:x.byTask[t.task]??0}))
})
for(const [name,data] of Object.entries({cells,tasks,metrics:stats,latency:timing,deltas,paired}))csv(name,data)
console.log('PASS',cells.length,'cells',deltas.length,'pair slots')
