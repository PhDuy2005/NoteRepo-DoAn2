// Local deterministic native-tool fixture for W6.4 API/SSE verification.
// Bind loopback only. Never use as a production provider.
const http = require('node:http');
const port = Number(process.env.W64_FIXTURE_PORT || 19084);
const mode = process.env.W64_FIXTURE_MODE || 'SUCCESS';
const delayMs = Number(process.env.W64_FIXTURE_DELAY_MS || 0);
if (!Number.isInteger(port) || port < 1024 || port > 65535) throw new Error('Invalid fixture port');
if (!['SUCCESS', 'PARTIAL', 'FALLBACK', 'CRITIC_FAILURE'].includes(mode)) throw new Error('Invalid fixture mode');
if (!Number.isInteger(delayMs) || delayMs < 0 || delayMs > 10000) throw new Error('Invalid fixture delay');
const server = http.createServer((req, res) => {
  if (req.method !== 'POST' || req.url !== '/v1/chat/completions') { res.writeHead(404).end(); return; }
  let body = '';
  req.setEncoding('utf8');
  req.on('data', chunk => { body += chunk; if (body.length > 1024 * 1024) req.destroy(); });
  req.on('end', () => {
    try {
      const request = JSON.parse(body);
      const messages = request.messages;
      const instruction = messages[0].content;
      let name, args;
      if (instruction.startsWith('Delegate planning')) {
        const last = messages.at(-1);
        if (mode === 'FALLBACK' || (mode === 'PARTIAL' && last.role !== 'user')) {
          res.writeHead(503).end();
          return;
        }
        if (last.role === 'user') {
          name = 'delegate'; args = { jobs: [{ role: 'PLANNER' }] };
        } else {
          const delegated = JSON.parse(last.content);
          const validated = JSON.parse(delegated.results[0]);
          if (!/^c_[0-9a-f-]{36}$/.test(validated.candidateRef)) throw new Error('No verified candidate');
          if (mode === 'CRITIC_FAILURE') {
            name = 'delegate'; args = { jobs: [{ role: 'CRITIC', candidateRef: validated.candidateRef }] };
          } else {
            name = 'submit_plan'; args = { candidateRef: validated.candidateRef };
          }
        }
      } else if (instruction.startsWith('Use snapshot')) {
        name = 'validate_plan'; args = { allocations: [{ task: 't1', start: 540, end: 600 }] };
      } else if (mode === 'CRITIC_FAILURE' && instruction.startsWith('Report one structured')) {
        res.writeHead(500).end();
        return;
      } else throw new Error('Unknown role');
      const response = { id: 'w64-fixture', object: 'chat.completion', created: 0, model: 'w64-fixture',
        choices: [{ index: 0, finish_reason: 'tool_calls', message: { role: 'assistant', content: '',
          tool_calls: [{ id: `call_${messages.length}`, type: 'function', function: { name, arguments: JSON.stringify(args) } }] } }],
        usage: { prompt_tokens: 8, completion_tokens: 3, total_tokens: 11 } };
      setTimeout(() => {
        if (!res.destroyed) {
          res.writeHead(200, { 'Content-Type': 'application/json' });
          res.end(JSON.stringify(response));
        }
      }, delayMs);
    } catch { res.writeHead(400).end(); }
  });
});
server.listen(port, '127.0.0.1', () => process.stdout.write(`W6.4 fixture ${mode} listening on 127.0.0.1:${port}\n`));
