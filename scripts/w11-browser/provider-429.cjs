const http = require('node:http');

const port = Number(process.argv[2]);
const server = http.createServer((request, response) => {
  if (request.method === 'GET' && request.url === '/health') {
    response.writeHead(200).end('ready');
    return;
  }
  if (request.method !== 'POST' || request.url !== '/v1/chat/completions') {
    response.writeHead(404).end();
    return;
  }
  request.resume();
  request.on('end', () => {
    // Keep request headers and prompts out of the registered evidence.
    console.log(JSON.stringify({ at: new Date().toISOString(), route: request.url, status: 429 }));
    response.writeHead(429, { 'Content-Type': 'application/json' }).end(JSON.stringify({
      error: { message: 'Controlled W11 rate limit', type: 'rate_limit_error' },
    }));
  });
});
server.listen(port, '127.0.0.1');
