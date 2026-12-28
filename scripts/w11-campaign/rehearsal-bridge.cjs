'use strict';

// Offline fixture bridge: the Java fixture chooses its port after the guard is
// listening. It is never used by the live receiver.
const http = require('node:http');
const { readFileSync } = require('node:fs');
const { PATH } = require('./guard.cjs');

function createRehearsalBridge(portFile) {
  return http.createServer((request, response) => {
    if (request.method !== 'POST' || request.url !== PATH) return response.writeHead(404).end();
    let port;
    try {
      const value = readFileSync(portFile, 'utf8').trim();
      if (!/^[0-9]{1,5}$/.test(value)) throw new Error('invalid port');
      port = Number(value);
      if (port < 1 || port > 65535) throw new Error('invalid port');
    } catch {
      return response.writeHead(503).end();
    }
    const call = http.request({ host: '127.0.0.1', port, method: 'POST', path: PATH,
      agent: false, headers: { 'content-type': 'application/json' } }, upstream => {
      response.writeHead(upstream.statusCode, { 'content-type': 'application/json' });
      upstream.pipe(response);
    });
    call.on('error', () => { if (!response.headersSent) response.writeHead(502); response.end(); });
    request.on('error', () => call.destroy());
    response.on('close', () => call.destroy());
    request.pipe(call);
  });
}

module.exports = { createRehearsalBridge };
