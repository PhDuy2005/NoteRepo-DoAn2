const assert = require('node:assert/strict');
const { randomUUID, randomBytes } = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const base = process.argv[2] || 'http://127.0.0.1:18184';
assert.match(base, /^http:\/\/127\.0\.0\.1:\d+$/);
async function call(path, { data, auth, status, extra = {} } = {}) {
  const headers = { ...extra, ...(data ? { 'Content-Type': 'application/json' } : {}), ...(auth ? { Authorization: `Bearer ${auth}` } : {}) };
  const res = await fetch(base + '/api/v1' + path, { method: data ? 'POST' : 'GET', headers, body: data ? JSON.stringify(data) : undefined, signal: AbortSignal.timeout(75000) });
  assert.equal(res.status, status, `${path} returned ${res.status}, expected ${status}`);
  return res;
}
function week() {
  const formatted = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', dateStyle: 'short' }).format(new Date());
  const now = new Date(new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date()) + 'T00:00:00Z');
  assert.ok(formatted && Number.isFinite(now.getTime()));
  now.setUTCDate(now.getUTCDate() + 7 - (now.getUTCDay() + 6) % 7);
  return now.toISOString().slice(0, 10);
}
const key = () => ({ 'Idempotency-Key': randomUUID() });
async function learner() {
  const username = 'w6sse_' + randomBytes(6).toString('hex');
  const password = randomBytes(24).toString('base64url');
  await call('/auth/register', { status: 201, data: { username, password, confirmPassword: password } });
  return (await (await call('/auth/login', { status: 200, data: { username, password } })).json()).data.accessToken;
}
async function main() {
  const auth = await learner();
  const outsider = await learner();
  await call('/profile', { auth, status: 201, data: { fullName: 'Simulated SSE learner' }, extra: key() });
  const course = (await (await call('/courses', { auth, status: 201, data: { name: 'Simulated SSE Course', color: '#4765BC' }, extra: key() })).json()).data;
  const weekStart = week();
  const version = (await call('/profile', { auth, status: 200 })).headers.get('X-Input-Version');
  const deadline = new Date(weekStart + 'T15:00:00Z');
  deadline.setUTCDate(deadline.getUTCDate() + 3);
  await call('/tasks', { auth, status: 201, extra: { ...key(), 'If-Match': `"input-${version}"` }, data: {
    courseId: course.id, title: 'Simulated SSE reading', type: 'OTHER', deadlineAt: deadline.toISOString(), estimatedMinutes: 60, importance: 2.0,
  } });
  const run = (await (await call('/planning-runs', { auth, status: 202, extra: key(), data: { weekStart } })).json()).data;
  const statusPath = '/planning-runs/' + run.runId;
  const streamPath = statusPath + '/events';
  const accept = { Accept: 'text/event-stream' };
  const opening = Date.now();
  const sse = await call(streamPath, { auth, status: 200, extra: accept });
  assert.match(sse.headers.get('Content-Type'), /^text\/event-stream/i);
  const initialMs = Date.now() - opening;
  const frames = await sse.text();
  assert.ok(initialMs < 4000, `Initial stream response took ${initialMs}ms`);
  const events = Array.from(frames.matchAll(/^data:([^\r\n]*)/gm), match => JSON.parse(match[1]));
  const terminal = events.at(-1);
  assert.equal(terminal.status, 'SUCCEEDED');
  assert.equal(terminal.runId, run.runId);
  assert.ok(terminal.revisionId > 0);
  const late = await call(streamPath, { auth, status: 200, extra: accept });
  assert.match(await late.text(), /"status":"SUCCEEDED"/);
  await call(streamPath, { status: 401, extra: accept });
  const forbidden = await call(streamPath, { auth: outsider, status: 404, extra: accept });
  assert.equal((await forbidden.json()).error.code, 'RUN_NOT_FOUND');
  const finalState = (await (await call(statusPath, { auth, status: 200 })).json()).data;
  assert.equal(finalState.revisionId, terminal.revisionId);
  const draft = (await (await call('/weeks/' + weekStart + '/plan', { auth, status: 200 })).json()).data;
  const revision = (await (await call('/plans/' + draft.planId + '/revisions/' + terminal.revisionId, { auth, status: 200 })).json()).data;
  assert.equal(draft.draftRevisionId, terminal.revisionId);
  assert.equal(draft.activeRevisionId, null);
  assert.ok(revision.sessions.length > 0);
  const applyVersion = (await call('/profile', { auth, status: 200 })).headers.get('X-Input-Version');
  const applyPath = '/plans/' + draft.planId + '/revisions/' + terminal.revisionId + '/apply';
  await call(applyPath, { auth, status: 200, data: {}, extra: { ...key(), 'If-Match': `"input-${applyVersion}"` } });
  const afterApply = (await (await call('/weeks/' + weekStart + '/plan', { auth, status: 200 })).json()).data;
  assert.equal(afterApply.activeRevisionId, terminal.revisionId);
  let evidence;
  if (process.env.W64_EXPECT_OUTCOME) {
    const files = fs.readdirSync(process.env.W64_TRACE_DIR).filter(name => name.endsWith('.jsonl'));
    const trace = files.flatMap(file => fs.readFileSync(path.join(process.env.W64_TRACE_DIR, file), 'utf8').trim().split(/\r?\n/).map(JSON.parse));
    const receipts = trace.filter(event => event.type === 'lifecycle' && event.outcome && event.model_calls != null);
    assert.equal(receipts.length, 1, 'Expected one execution receipt in fresh trace directory');
    const receipt = receipts[0];
    assert.equal(receipt.outcome, process.env.W64_EXPECT_OUTCOME);
    const fallback = receipt.outcome === 'FALLBACK';
    assert.equal(receipt.actual_strategy, fallback ? 'DETERMINISTIC' : 'MULTI_AGENT');
    assert.equal(receipt.provenance, fallback ? 'RULE_BASED' : 'AI');
    if (process.env.W64_EXPECT_TERMINATION) assert.equal(receipt.termination, process.env.W64_EXPECT_TERMINATION);
    const stats = await (await fetch(process.env.W64_FIXTURE_STATS)).json();
    const runTrace = trace.filter(event => event.run_id === receipt.run_id);
    const count = type => runTrace.filter(event => event.type === type).length;
    assert.equal(receipt.model_calls, stats.requestCount, 'Receipt model calls versus provider requests');
    assert.equal(receipt.model_calls, count('transport_span'), 'Receipt model calls versus transport spans');
    assert.equal(receipt.tool_calls, count('tool_call'), 'Receipt tool calls versus admitted tool events');
    assert.equal(receipt.tool_calls + count('tool_rejected'), stats.toolCalls,
      'Admitted and rejected tool events versus provider tool responses');
    if (process.env.W64_EXPECT_CANDIDATES) assert.equal(receipt.candidates, Number(process.env.W64_EXPECT_CANDIDATES));
    if (process.env.W64_EXPECT_PLANNER_REJECTED) {
      assert.equal(stats.plannerRejected, Number(process.env.W64_EXPECT_PLANNER_REJECTED));
    }
    if (process.env.W64_EXPECT_FEEDBACK === '1') assert.ok(stats.feedbackAccepted > 0);
    if (process.env.W64_EXPECT_OVERLAP === '1') {
      assert.ok(stats.spans.some(a => a.role === 'planner' && stats.spans.some(b => b.role === 'critic' && a.startMs < b.endMs && b.startMs < a.endMs)), 'Planner and Critic transport did not overlap');
    }
    evidence = { outcome: receipt.outcome, termination: receipt.termination, actualStrategy: receipt.actual_strategy, provenance: receipt.provenance, modelCalls: receipt.model_calls, toolCalls: receipt.tool_calls, rejectedTools: count('tool_rejected'), stats };
  }
  console.log(JSON.stringify({ base, runId: run.runId, weekStart, initialMs, statuses: events.map(e => e.status), revisionId: terminal.revisionId, sessions: revision.sessions.length, lateReplay: 200, unauthenticated: 401, otherOwner: 404, persistedDraft: true, activeRevision: afterApply.activeRevisionId, evidence }));
}
main().catch(e => { console.error(e.message); process.exitCode = 1; });
