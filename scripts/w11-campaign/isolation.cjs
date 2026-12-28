'use strict';

const assert = require('node:assert/strict');
const { once } = require('node:events');
const { readFileSync } = require('node:fs');
const http = require('node:http');
const net = require('node:net');
const { CampaignGuard, createCampaignProxy, createCaller, PATH } = require('./guard.cjs');

const CAMPAIGN = 'isolated-offline';
const PHASE = 'T06-OPENAI';
const ATTEMPT = 'E1-isolation-probe';
const MODEL = 'loopback-model';
const UPSTREAM = 19081;
const PROXY = 19080;
const FIXTURE_GATEWAY_TOKEN = 'fixture-gateway-token';

function observation(event, fields) {
  process.stdout.write(JSON.stringify({ event, ...fields }) + '\n');
}

async function serve() {
  const resources = { tokenLimit: 100, costLimitPicoUsd: '1000' };
  const route = {
    id: 'isolation-fixture', host: '127.0.0.1', port: UPSTREAM, account: 'fixture', model: MODEL,
    family: 'openai-compatible',
    rateCard: { route: 'isolation-fixture', account: 'fixture', model: MODEL, allFeesIncluded: true,
      inputMicroUsdPerMillion: 1, outputMicroUsdPerMillion: 1, fixedFeePicoUsd: '0' },
  };
  const guard = new CampaignGuard({
    campaign: CAMPAIGN, cap: 1, model: MODEL, resources, phases: [{ id: PHASE, cap: 1, resources, route }],
    attempts: [{ id: ATTEMPT, phase: PHASE, strategy: 'E1', cap: 1, deadline: Date.now() + 60_000 }],
  }, { audit: event => {
    if (event.event === 'stop') observation('stop', event);
  } });
  const upstream = http.createServer((request, response) => {
    const gatewayCredentialMatches = request.headers.authorization === `Bearer ${FIXTURE_GATEWAY_TOKEN}`;
    observation('upstream', { id: request.headers['x-dispatch-id'], path: request.url,
      counters: guard.snapshot(), gatewayCredentialMatches });
    request.resume();
    if (!gatewayCredentialMatches) {
      response.writeHead(401).end();
      return;
    }
    response.writeHead(503, { 'Retry-After': '0' }).end(JSON.stringify({
      model: MODEL, usage: { prompt_tokens: 2, completion_tokens: 1 },
      error: { code: 'fixture', message: 'unexpected offline fault' },
    }));
  });
  upstream.listen(UPSTREAM, '127.0.0.1');
  await once(upstream, 'listening');
  guard.openPhase(PHASE);
  const proxy = createCampaignProxy(guard, UPSTREAM, { upstreamBearerToken: FIXTURE_GATEWAY_TOKEN });
  proxy.prependListener('request', request => observation('ingress', { id: request.headers['x-dispatch-id'] }));
  proxy.listen(PROXY, '0.0.0.0');
  await once(proxy, 'listening');
  observation('ready');
}

async function blocked(host) {
  const socket = net.connect({ host, port: UPSTREAM, timeout: 2000 });
  try {
    await new Promise((resolve, reject) => {
      socket.once('connect', () => reject(new Error('Direct upstream connection succeeded')));
      socket.once('timeout', () => reject(new Error('Direct upstream connection did not definitively fail')));
      socket.once('error', resolve);
    }).then(error => assert.equal(error.code, 'ECONNREFUSED'));
  } finally {
    socket.destroy();
  }
  return { host, port: UPSTREAM, code: 'ECONNREFUSED' };
}

async function probe(host) {
  const routes = readFileSync('/proc/net/route', 'utf8').trim().split('\n').slice(1);
  assert.equal(routes.length, 1, 'Caller must have only its isolated bridge route');
  assert.match(routes[0], /^eth0\s+(?!00000000)\w+\s+00000000\s/);
  const bypass = await Promise.all([blocked('127.0.0.1'), blocked(host)]);
  const turn = createCaller({
    host, port: PROXY, campaign: CAMPAIGN, phase: PHASE, attempt: ATTEMPT, deadline: Date.now() + 5000,
  })({ model: MODEL });
  assert.equal((await turn.send()).status, 503);
  observation('caller', { id: turn.id, bypass, defaultRoutes: 0, expectedUpstreamPath: PATH });
}

const mode = process.argv[2];
const run = mode === 'serve' ? serve : mode === 'probe' ? () => probe(process.argv[3]) : null;
if (!run) throw new Error('Expected serve or probe');
run().catch(error => { console.error(error); process.exitCode = 1; });
