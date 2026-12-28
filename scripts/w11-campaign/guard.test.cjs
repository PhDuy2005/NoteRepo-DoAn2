'use strict';

const assert = require('node:assert/strict');
const { once } = require('node:events');
const http = require('node:http');
const { test } = require('node:test');
const { CampaignGuard, createCampaignProxy, createCaller, PATH } = require('./guard.cjs');

const FIRST = 'T06-OPENAI';
const NEXT = 'T07-PRODUCT';
const CAMPAIGN = 'w11-l02-c-offline';
const MODEL = 'loopback-model';

function listen(server) {
  server.listen(0, '127.0.0.1');
  return once(server, 'listening').then(() => server.address().port);
}

function attempt(id, cap, strategy = 'E4', phase = FIRST) {
  return { id, cap, strategy, phase };
}

async function fixture(t, {
  cap = 10, phases = [{ id: FIRST, cap: 10 }], attempts = [attempt('sample', 4)],
  beforeAdmission, upstreamBearerToken, fault = (_request, response) => response.end('{}'),
} = {}) {
  const ingress = [];
  const upstream = [];
  const deadline = Date.now() + 10_000;
  const guard = new CampaignGuard({
    campaign: CAMPAIGN, cap, model: MODEL, phases, dispatchOnly: true,
    attempts: attempts.map(row => ({ ...row, deadline })),
  });
  const observed = http.createServer((request, response) => {
    upstream.push({ id: request.headers['x-dispatch-id'], route: request.url });
    request.resume();
    request.once('end', () => fault(request, response));
  });
  t.after(() => { observed.close(); observed.closeAllConnections(); });
  const proxy = createCampaignProxy(guard, await listen(observed), { beforeAdmission, upstreamBearerToken });
  proxy.prependListener('request', request => ingress.push(request.headers['x-dispatch-id']));
  t.after(() => { proxy.close(); proxy.closeAllConnections(); });
  const port = await listen(proxy);
  return {
    guard, upstream, ingress,
    turn(id = 'sample', phase = FIRST) {
      return createCaller({ host: '127.0.0.1', port, campaign: CAMPAIGN, phase, attempt: id, deadline })({ model: MODEL });
    },
    record() {
      return { ingress: ingress.length, upstream: upstream.length, ...guard.snapshot() };
    },
  };
}

function reason(result, expected) {
  assert.equal(result.status, 409);
  assert.equal(JSON.parse(result.body).reason, expected);
}

function report(t, f) {
  t.diagnostic(JSON.stringify(f.record()));
}

test('C-T01: last slot is atomic across E4 children', async t => {
  for (const level of ['ATTEMPT', 'PHASE', 'CAMPAIGN']) {
    await t.test(level, { timeout: 5000 }, async t => {
      const secondPhase = level === 'CAMPAIGN' ? NEXT : FIRST;
      const warmup = level === 'ATTEMPT' ? 'sample' : 'warmup';
      const attempts = [attempt('sample', level === 'ATTEMPT' ? 2 : 4, 'E4', secondPhase)];
      if (warmup !== 'sample') attempts.push(attempt(warmup, 4));
      let arrivals = 0;
      const barrier = Promise.withResolvers();
      const phases = [{ id: FIRST, cap: level === 'PHASE' ? 2 : 8 }];
      if (secondPhase !== FIRST) phases.push({ id: NEXT, cap: 8 });
      const f = await fixture(t, {
        cap: level === 'CAMPAIGN' ? 2 : 8, phases, attempts,
        beforeAdmission: async () => {
          arrivals += 1;
          if (arrivals === 3) barrier.resolve();
          if (arrivals === 2) await barrier.promise;
        },
      });
      f.guard.openPhase(FIRST);
      assert.equal((await f.turn(warmup).send()).status, 200);
      assert.equal(f.upstream.length, 1);
      if (secondPhase !== FIRST) f.guard.openPhase(secondPhase);
      const children = [f.turn('sample', secondPhase), f.turn('sample', secondPhase)];
      const results = await Promise.all(children.map(turn => turn.send()));
      const winner = results.findIndex(result => result.status === 200);
      assert.notEqual(winner, -1);
      reason(results[1 - winner], level + '_CAP');
      assert.equal(f.upstream[1].id, children[winner].id);
      reason(await f.turn('sample', secondPhase).send(), level + '_CAP');
      assert.deepEqual(f.record(), {
        ingress: 4, upstream: 2, campaign: 2,
        phases: secondPhase === FIRST ? { [FIRST]: 2 } : { [FIRST]: 1, [NEXT]: 1 },
        attempts: warmup === 'sample' ? { sample: 2 } : { sample: 1, warmup: 1 },
        stopped: null,
      });
      report(t, f);
    });
  }
});

test('C-T01: E0 and independently zero phase/campaign caps', async t => {
  for (const level of ['ATTEMPT', 'PHASE', 'CAMPAIGN']) {
    await t.test(level, async t => {
      const f = await fixture(t, {
        cap: level === 'CAMPAIGN' ? 0 : 8,
        phases: [{ id: FIRST, cap: level === 'PHASE' ? 0 : 8 }],
        attempts: [level === 'ATTEMPT' ? attempt('sample', 0, 'E0') : attempt('sample', 4)],
      });
      reason(await f.turn().send(), 'ATTEMPT_NOT_OPEN');
      f.guard.openPhase(FIRST);
      reason(await f.turn().send(), level + '_CAP');
      assert.equal(f.upstream.length, 0);
      assert.equal(f.guard.snapshot().campaign, 0);
      assert.equal(f.guard.snapshot().phases[FIRST], 0);
      assert.equal(f.guard.snapshot().attempts.sample, 0);
      report(t, f);
    });
  }
});

test('C-T01: cancel before admission costs zero', { timeout: 5000 }, async t => {
  const entered = Promise.withResolvers();
  const disconnected = Promise.withResolvers();
  const f = await fixture(t, {
    beforeAdmission: async signal => {
      entered.resolve();
      if (!signal.aborted) await once(signal, 'abort');
      disconnected.resolve();
    },
  });
  f.guard.openPhase(FIRST);
  const controller = new AbortController();
  const result = assert.rejects(f.turn().send(controller.signal), { name: 'AbortError' });
  await entered.promise;
  controller.abort();
  await result;
  await disconnected.promise;
  assert.deepEqual(f.record(), {
    ingress: 1, upstream: 0, campaign: 0, phases: { [FIRST]: 0 }, attempts: { sample: 0 }, stopped: null,
  });
  report(t, f);
});

test('C-T01: cancel after upstream acceptance retains debit', { timeout: 5000 }, async t => {
  const received = Promise.withResolvers();
  const closed = Promise.withResolvers();
  const f = await fixture(t, {
    attempts: [attempt('sample', 1)],
    fault: (_request, response) => {
      response.once('close', closed.resolve);
      received.resolve();
    },
  });
  f.guard.openPhase(FIRST);
  const controller = new AbortController();
  const result = assert.rejects(f.turn().send(controller.signal), { name: 'AbortError' });
  await received.promise;
  controller.abort();
  await result;
  await closed.promise;
  reason(await f.turn().send(), 'ATTEMPT_CAP');
  assert.equal(f.upstream.length, 1);
  assert.equal(f.guard.snapshot().campaign, 1);
  assert.equal(f.guard.snapshot().phases[FIRST], 1);
  assert.equal(f.guard.snapshot().attempts.sample, 1);
  report(t, f);
});

test('C-T01: admitted children overlap with distinct IDs', { timeout: 5000 }, async t => {
  const bothUpstream = Promise.withResolvers();
  let inFlight = 0;
  const f = await fixture(t, {
    attempts: [attempt('sample', 2)],
    fault: async (_request, response) => {
      inFlight += 1;
      if (inFlight === 2) bothUpstream.resolve();
      await bothUpstream.promise;
      response.end('{}');
      inFlight -= 1;
    },
  });
  f.guard.openPhase(FIRST);
  const children = [f.turn(), f.turn()];
  assert.deepEqual((await Promise.all(children.map(turn => turn.send()))).map(result => result.status), [200, 200]);
  assert.deepEqual(new Set(f.upstream.map(request => request.id)), new Set(children.map(turn => turn.id)));
  assert.equal(new Set(children.map(turn => turn.id)).size, 2);
  reason(await f.turn().send(), 'ATTEMPT_CAP');
  assert.equal(f.guard.snapshot().campaign, 2);
  report(t, f);
});

test('C-T01: approved cap ceilings reject out-of-range manifests', () => {
  const deadline = Date.now() + 10_000;
  const phases = [
    { id: FIRST, cap: 300 }, { id: 'T06-OLLAMA', cap: 300 }, { id: NEXT, cap: 1344 },
  ];
  const attempts = [0, 4, 12, 20, 20].map((cap, index) => ({
    ...attempt('sample-' + index, cap, 'E' + index), deadline,
  }));
  const manifest = { campaign: CAMPAIGN, cap: 1944, model: MODEL, phases, attempts, dispatchOnly: true };
  assert.doesNotThrow(() => new CampaignGuard(manifest));
  assert.throws(() => new CampaignGuard({ ...manifest, cap: 1945 }), RangeError);
  for (const [index, phase] of phases.entries()) {
    const invalid = phases.with(index, { ...phase, cap: phase.cap + 1 });
    assert.throws(() => new CampaignGuard({ ...manifest, phases: invalid }), RangeError);
  }
  for (const [index, row] of attempts.entries()) {
    const invalid = attempts.with(index, { ...row, cap: row.cap + 1 });
    assert.throws(() => new CampaignGuard({ ...manifest, attempts: invalid }), RangeError);
  }
});

test('C-T02: no automatic follow-ups on either hop', async t => {
  const faults = [
    ['503 E1 harness turn', 'E1', 503, { 'Retry-After': '0' }],
    ['503 E2 harness turn', 'E2', 503, { 'Retry-After': '0' }],
    ['503 E4 harness turn', 'E4', 503, { 'Retry-After': '0' }],
    ['429', 'E4', 429, { 'Retry-After': '0' }],
    ['307', 'E4', 307, { Location: '/redirect-canary' }],
    ['401', 'E4', 401, { 'WWW-Authenticate': 'Basic realm="loopback"' }],
    ['403', 'E4', 403, { 'WWW-Authenticate': 'Bearer realm="loopback"' }],
    ['disconnect', 'E4', 502, null],
  ];
  for (const [name, strategy, status, headers] of faults) {
    await t.test(name, { timeout: 5000 }, async t => {
      const f = await fixture(t, {
        attempts: [attempt('sample', 1, strategy)],
        upstreamBearerToken: 'fixture-gateway-token',
        fault: (request, response) => {
          assert.equal(request.headers.authorization === 'Bearer fixture-gateway-token', true);
          if (headers === null) return response.destroy();
          response.writeHead(status, headers).end('{}');
        },
      });
      f.guard.openPhase(FIRST);
      const turn = f.turn();
      assert.equal((await turn.send()).status, status);
      assert.deepEqual(f.upstream, [{ id: turn.id, route: PATH }]);
      assert.deepEqual(f.ingress, [turn.id]);
      assert.equal(f.guard.snapshot().campaign, 1);
      assert.equal(f.guard.snapshot().phases[FIRST], 1);
      assert.equal(f.guard.snapshot().attempts.sample, 1);
      if (headers === null) reason(await f.turn().send(), 'ATTEMPT_CAP');
      report(t, f);
    });
  }
});

test('C-T02: malformed gateway credentials fail before starting a proxy', () => {
  for (const token of ['', 'Bearer value', 'value\r\n', null]) {
    assert.throws(() => createCampaignProxy(null, 19081, { upstreamBearerToken: token }),
      { message: 'Invalid gateway bearer token' });
  }
});

test('C-T02: a new logical repair is counted; explicit duplicate closes the campaign', async t => {
  const f = await fixture(t, {
    fault: (_request, response) => response.end('{"candidate":' + (f.upstream.length > 1) + '}'),
  });
  f.guard.openPhase(FIRST);
  const first = f.turn();
  assert.equal(JSON.parse((await first.send()).body).candidate, false);
  const repair = f.turn();
  assert.notEqual(repair.id, first.id);
  assert.equal(JSON.parse((await repair.send()).body).candidate, true);
  reason(await first.send(), 'DUPLICATE_DISPATCH');
  const blocked = f.turn();
  reason(await blocked.send(), 'CAMPAIGN_STOPPED');
  assert.deepEqual(f.ingress, [first.id, repair.id, first.id, blocked.id]);
  assert.deepEqual(f.upstream.map(request => request.id), [first.id, repair.id]);
  assert.equal(f.guard.snapshot().stopped, 'DUPLICATE_DISPATCH');
  assert.equal(f.guard.snapshot().campaign, 2);
  report(t, f);
});
