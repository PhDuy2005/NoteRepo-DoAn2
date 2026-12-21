// Local deterministic native-tool fixture for W6.4 API/SSE verification.
// Bind loopback only. Never use as a production provider.
const http = require('node:http');
const { performance } = require('node:perf_hooks');
const port = Number(process.env.W64_FIXTURE_PORT || 19084);
const mode = process.env.W64_FIXTURE_MODE || 'SUCCESS';
const delayMs = Number(process.env.W64_FIXTURE_DELAY_MS || 0);
const stats = { requestCount: 0, toolCalls: 0, feedbackAccepted: 0, plannerRejected: 0, spans: [] };
const candidatePattern = /^c_[0-9a-f-]{36}$/;
const criticModes = ['CRITIC_FAILURE', 'CRITIC_BUSINESS_FAILURE', 'CRITIC_INVALID_ARGS', 'CRITIC_INVALID_OBSERVATION'];
const feedbackMode = ['FEEDBACK_REPAIR', 'FEEDBACK_W5_REJECT'].includes(mode);
const parallelMode = ['PARALLEL', 'PARALLEL_CRITIC_FAILURE'].includes(mode);
let pending;
if (!Number.isInteger(port) || port < 1024 || port > 65535) throw new Error('Invalid fixture port');
if (!['SUCCESS', 'PARTIAL', 'FALLBACK', 'PLANNER_REPAIR', ...criticModes].includes(mode)
    && !feedbackMode && !parallelMode) throw new Error('Invalid fixture mode');
if (!Number.isInteger(delayMs) || delayMs < 0 || delayMs > 10000) throw new Error('Invalid fixture delay');
const server = http.createServer((req, res) => {
  if (req.method === 'GET' && req.url === '/stats') {
    res.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify(stats));
    return;
  }
  if (req.method !== 'POST' || req.url !== '/v1/chat/completions') { res.writeHead(404).end(); return; }
  let body = '';
  const span = { role: 'unknown', startMs: performance.now() };
  stats.spans.push(span);
  const id = ++stats.requestCount;
  const fail = status => { span.endMs = performance.now(); res.writeHead(status).end(); };
  req.setEncoding('utf8');
  req.on('data', chunk => { body += chunk; if (body.length > 1024 * 1024) req.destroy(); });
  req.on('end', () => {
    try {
      const request = JSON.parse(body);
      const messages = request.messages;
      const instruction = messages[0].content;
      const content = messages.find(message => message.role === 'user').content;
      const candidateLine = content.match(/\nVerified context: ([^\n]+)/);
      const verified = candidateLine && JSON.parse(candidateLine[1]);
      let name, args;
      if (instruction.startsWith('Delegate planning')) {
        span.role = 'supervisor';
        const last = messages.at(-1);
        const replies = messages.filter(message => message.role === 'tool');
        const turns = replies.length;
        if (mode === 'FALLBACK' || (mode === 'PARTIAL' && last.role !== 'user')) {
          fail(503);
          return;
        }
        if (last.role === 'user') {
          name = 'delegate'; args = { jobs: [{ role: 'PLANNER' }] };
        } else {
          const delegated = JSON.parse(last.content);
          const [result, critique] = delegated.results.map(value => JSON.parse(value));
          const earlier = () => JSON.parse(JSON.parse(replies[0].content).results[0]).candidateRef;
          const rejected = /^a_[0-9a-f-]{36}$/.test(result.attemptRef);
          if (rejected) stats.plannerRejected++;
          const recovering = turns === 2 && criticModes.includes(mode) || turns === 3 && mode === 'FEEDBACK_W5_REJECT';
          const candidateRef = recovering ? earlier() : result.candidateRef;
          if (turns === 1 && mode === 'PLANNER_REPAIR' && rejected) {
            name = 'delegate'; args = { jobs: [{ role: 'PLANNER', attemptRef: result.attemptRef }] };
          } else if (!candidatePattern.test(candidateRef)) {
            throw new Error('No verified candidate');
          } else if (turns === 1 && (criticModes.includes(mode) || feedbackMode || parallelMode)) {
            const jobs = [{ role: 'CRITIC', candidateRef }];
            if (parallelMode) jobs.unshift({ role: 'PLANNER', candidateRef });
            name = 'delegate'; args = { jobs };
          } else if (feedbackMode && turns === 2) {
            if (!/^q_[0-9a-f-]{36}$/.test(result.critiqueRef)) throw new Error('No critique reference');
            name = 'delegate'; args = { jobs: [{ role: 'PLANNER', candidateRef, critiqueRef: result.critiqueRef }] };
          } else {
            if (mode === 'PARALLEL' && critique?.code !== 'OK') throw new Error('Missing parallel Critic result');
            if (mode === 'FEEDBACK_W5_REJECT' && (!rejected || !result.violations?.includes('PRIORITY_BELOW_FALLBACK'))) {
              throw new Error('Expected the W5 priority gate to reject the feedback-driven proposal');
            }
            name = 'submit_plan'; args = { candidateRef };
          }
        }
      } else if (instruction.startsWith('Use snapshot')) {
        span.role = 'planner';
        const feedbackLine = content.match(/\nValidated critique: ([^\n]+)/);
        if (feedbackMode && verified) {
          const feedback = feedbackLine && JSON.parse(feedbackLine[1]);
          if (feedback?.candidateRef !== verified.candidateRef || feedback?.observation !== 'NONE') {
            throw new Error('Expected validated Critic feedback in native Planner request');
          }
          stats.feedbackAccepted++;
        } else if (feedbackLine) throw new Error('Unexpected feedback in independent Planner request');
        const start = verified ? 600 : 540;
        const allocations = mode === 'PLANNER_REPAIR' && !verified || mode === 'FEEDBACK_W5_REJECT' && verified
          ? [] : [{ task: 't1', start, end: start + 60 }];
        name = 'validate_plan'; args = { allocations };
      } else if (instruction.startsWith('Report one structured')) {
        span.role = 'critic';
        if (mode === 'CRITIC_FAILURE') {
          fail(500);
          return;
        }
        if (!candidatePattern.test(verified?.candidateRef)) throw new Error('Missing Critic context');
        const candidateRef = ['CRITIC_BUSINESS_FAILURE', 'PARALLEL_CRITIC_FAILURE'].includes(mode)
          ? 'c_00000000-0000-0000-0000-000000000000' : verified.candidateRef;
        const observation = mode === 'CRITIC_INVALID_OBSERVATION' ? 'fixture_unapproved' : 'NONE';
        name = 'report_critique'; args = mode === 'CRITIC_INVALID_ARGS' ? { observation } : { candidateRef, observation };
      } else throw new Error('Unknown role');
      const response = { id: 'w64-fixture', object: 'chat.completion', created: 0, model: 'w64-fixture',
        choices: [{ index: 0, finish_reason: 'tool_calls', message: { role: 'assistant', content: '',
          tool_calls: [{ id: `call_${id}`, type: 'function', function: { name, arguments: JSON.stringify(args) } }] } }],
        usage: { prompt_tokens: 8, completion_tokens: 3, total_tokens: 11 } };
      const respond = () => setTimeout(() => {
        span.endMs = performance.now();
        if (!res.destroyed) {
          stats.toolCalls++;
          res.writeHead(200, { 'Content-Type': 'application/json' });
          res.end(JSON.stringify(response));
        }
      }, delayMs + (mode === 'PARALLEL_CRITIC_FAILURE' && span.role === 'planner' && verified ? 300 : 0));
      if (!parallelMode || span.role === 'supervisor' || !verified) {
        respond();
      } else if (!pending) {
        const timeout = setTimeout(() => { pending = undefined; fail(504); }, 3000);
        pending = { role: span.role, timeout, respond };
      } else if (span.role !== pending.role) {
        clearTimeout(pending.timeout);
        pending.respond();
        pending = undefined;
        respond();
      } else {
        fail(400);
      }
    } catch { fail(400); }
  });
});
server.listen(port, '127.0.0.1', () => process.stdout.write(`W6.4 fixture ${mode} listening on 127.0.0.1:${port}\n`));
