'use strict';

const assert = require('node:assert/strict');
const { fork } = require('node:child_process');
const { once } = require('node:events');
const { mkdirSync, readFileSync } = require('node:fs');
const http = require('node:http');
const { connect } = require('node:net');
const { resolve } = require('node:path');
const { test } = require('node:test');
const { setTimeout: delay } = require('node:timers/promises');
const { CampaignGuard, createCampaignProxy, createCaller } = require('./guard.cjs');
const { startOfflineCampaign } = require('./campaign-process.cjs');
const { attemptDeadlines, bindOfflinePhase, bindOfflineSolSequence, prepareManifest, serializedManifest } =
  require('./manifest.cjs');

const FIRST = 'T06-OPENAI';
const LOCAL = 'T06-OLLAMA';
const NEXT = 'T07-PRODUCT';
const CAMPAIGN = 'w11-offline';
const ACCOUNT = 'synthetic-account';
const MODEL = 'offline-model';
const BIG = { tokenLimit: 1000, costLimitPicoUsd: '1000' };
const usage = (input, output = 1) => ({ model: MODEL, usage: { prompt_tokens: input, completion_tokens: output } });
const wire = (response, payload) => response.end(JSON.stringify(payload));

function route(port, overrides = {}) {
  return { id: 'fixture-route', account: ACCOUNT, host: '127.0.0.1', port, model: MODEL,
    family: 'openai-compatible',
    rateCard: { route: 'fixture-route', account: ACCOUNT, model: MODEL, allFeesIncluded: true,
      inputMicroUsdPerMillion: 1, outputMicroUsdPerMillion: 2, fixedFeePicoUsd: '1' },
    ...overrides };
}

function manifest(port, { phase = FIRST, phaseLimits = BIG, limits = BIG, routeOverrides,
  second = false, acceptedAt = Date.now(), attempts } = {}) {
  const deadline = attemptDeadlines(acceptedAt).compute;
  return {
    campaign: CAMPAIGN, cap: 12, model: MODEL, resources: limits,
    phases: [{ id: phase, cap: 10, resources: phaseLimits, route: route(port, routeOverrides) },
      ...(second ? [{ id: NEXT, cap: 6, resources: BIG, route: route(port) }] : [])],
    attempts: attempts ?? [
      { id: 'sample', phase, strategy: 'E4', cap: 4, deadline },
      { id: 'future', phase: second ? NEXT : phase, strategy: 'E4', cap: 4, deadline },
    ],
  };
}

async function listen(server, t) {
  t.after(() => { server.close(); server.closeAllConnections(); });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  return server.address().port;
}

async function witness(t, fault = (_id, response) => wire(response, usage(1))) {
  const counts = [];
  const port = await listen(http.createServer((request, response) => {
    const id = request.headers['x-dispatch-id'];
    counts.push(id);
    request.resume();
    request.once('end', () => fault(id, response));
  }), t);
  return { counts, port };
}

function turn(port, phase = FIRST, attempt = 'sample', payload = { model: MODEL }) {
  return createCaller({ host: '127.0.0.1', port, campaign: CAMPAIGN,
    phase, attempt, deadline: Date.now() + 10_000 })(payload);
}

async function fixture(t, options = {}) {
  const upstream = await witness(t, options.fault);
  const guard = new CampaignGuard(manifest(upstream.port, options), {
    audit: options.audit, clock: options.clock, readCampaignCount: options.readCampaignCount,
  });
  const proxy = createCampaignProxy(guard, options.proxyPort ?? upstream.port, options);
  const port = await listen(proxy, t);
  return { guard, upstream, turn: (phase, attempt, payload) => turn(port, phase, attempt, payload) };
}

async function denied(call, reason) {
  const result = await call.send();
  assert.equal(result.status, 409);
  assert.equal(JSON.parse(result.body).reason, reason);
}

test('C-T03: both scope thresholds stop at equality and above', async t => {
  for (const level of [FIRST, 'campaign']) {
    for (const dimension of ['TOKEN', 'COST']) {
      for (const overshoot of [0, 1]) {
        await t.test(`${level} ${dimension} +${overshoot}`, async t => {
          const target = dimension === 'TOKEN'
            ? { ...BIG, tokenLimit: 5 } : { ...BIG, costLimitPicoUsd: '7' };
          const f = await fixture(t, {
            [level === FIRST ? 'phaseLimits' : 'limits']: target,
            fault: (_id, reply) => wire(reply, usage(4 + overshoot)),
          });
          f.guard.openPhase(FIRST);
          assert.equal((await f.turn().send()).status, 200);
          await denied(f.turn(), 'CAMPAIGN_STOPPED');
          assert.equal(f.upstream.counts.length, 1);
          const stop = f.guard.resourceReport().stop;
          assert.equal(stop.reason, `${level}:${dimension}_THRESHOLD`);
          const scope = level === FIRST ? stop.resources.phases[FIRST] : stop.resources.campaign;
          assert.equal(dimension === 'TOKEN' ? scope.tokenOvershoot : scope.costOvershootPicoUsd, String(overshoot));
        });
      }
    }
  }
});

test('C-T03: reverse completion, duplicate usage and billing replace estimates after stop', { timeout: 5000 }, async t => {
  const both = Promise.withResolvers();
  const firstUpstream = Promise.withResolvers();
  const waiting = [];
  const f = await fixture(t, {
    phaseLimits: { tokenLimit: 5, costLimitPicoUsd: '100' },
    fault: (id, response) => {
      waiting.push({ id, response });
      firstUpstream.resolve();
      if (waiting.length === 2) both.resolve();
    },
  });
  f.guard.openPhase(FIRST);
  const first = f.turn();
  const firstReply = first.send();
  await firstUpstream.promise;
  const second = f.turn();
  const secondReply = second.send();
  await both.promise;
  wire(waiting[1].response, usage(4));
  assert.equal((await secondReply).status, 200);
  await denied(f.turn(), 'CAMPAIGN_STOPPED');
  const stop = f.guard.resourceReport().stop;
  assert.deepEqual(stop.resources.campaign.inFlight, [first.id]);
  wire(waiting[0].response, usage(3));
  assert.equal((await firstReply).status, 200);
  f.guard.observe(second.id, usage(4));
  f.guard.bill(second.id, ACCOUNT, '2');
  f.guard.bill(second.id, ACCOUNT, '2');
  const report = f.guard.resourceReport();
  assert.deepEqual(report.stop, stop);
  assert.equal(report.current.campaign.input, '7');
  assert.equal(report.current.campaign.output, '2');
  assert.equal(report.current.phases[FIRST].tokenOvershoot, '4');
  assert.equal(report.current.campaign.observedPicoUsd, '8');
  assert.equal(report.current.campaign.estimatedPicoUsd, '6');
  assert.equal(report.current.campaign.billedPicoUsd, '2');
  assert.deepEqual(report.current.campaign.billingUnreconciled, [first.id]);
  assert.deepEqual(report.current.campaign.usageUnknown, []);
  assert.deepEqual(f.upstream.counts, [first.id, second.id]);
  t.diagnostic(JSON.stringify({ stop: stop.resources.campaign, drained: report.current.campaign }));
});

test('C-T03: local Ollama zero cost requires verified local route; observed charge stops', async t => {
  const f = await fixture(t, {
    phase: LOCAL, phaseLimits: { tokenLimit: 100, costLimitPicoUsd: '0' },
    routeOverrides: { family: 'ollama', localVerified: true, rateCard: undefined },
  });
  f.guard.openPhase(LOCAL);
  const call = f.turn(LOCAL);
  assert.equal((await call.send()).status, 200);
  assert.equal(f.guard.resourceReport().current.phases[LOCAL].observedPicoUsd, '0');
  f.guard.bill(call.id, ACCOUNT, '1');
  await denied(f.turn(LOCAL), 'CAMPAIGN_STOPPED');
  assert.equal(f.guard.snapshot().stopped, 'LOCAL_ROUTE_CHARGED');
  assert.equal(f.upstream.counts.length, 1);
});

test('C-T03: reconciled billing can reduce the total after a cost stop without reopening', async t => {
  const f = await fixture(t, { limits: { ...BIG, costLimitPicoUsd: '4' } });
  f.guard.openPhase(FIRST);
  const call = f.turn();
  assert.equal((await call.send()).status, 200);
  const stop = f.guard.resourceReport().stop;
  assert.equal(stop.reason, 'campaign:COST_THRESHOLD');
  assert.equal(stop.resources.campaign.observedPicoUsd, '4');
  f.guard.bill(call.id, ACCOUNT, '1');
  assert.equal(f.guard.resourceReport().current.campaign.observedPicoUsd, '1');
  assert.deepEqual(f.guard.resourceReport().stop, stop);
  await denied(f.turn(), 'CAMPAIGN_STOPPED');
  assert.equal(f.upstream.counts.length, 1);
});

test('C-T04: missing / invalid usage closes the gate and later evidence retains stop', async t => {
  for (const [name, payload] of [['missing', {}], ['invalid', usage(-1)], ['partial', { usage: { prompt_tokens: 2 } }],
    ['string', usage('2')], ['unsafe', usage(Number.MAX_SAFE_INTEGER + 1)]]) {
    await t.test(name, async t => {
      const f = await fixture(t, { fault: (_id, reply) => wire(reply, payload) });
      f.guard.openPhase(FIRST);
      const call = f.turn();
      assert.equal((await call.send()).status, 200);
      const stop = f.guard.resourceReport().stop;
      assert.deepEqual(stop.resources.campaign.usageUnknown, [call.id]);
      assert.equal(stop.resources.campaign.costStatus, 'UNAVAILABLE');
      f.guard.observe(call.id, usage(2));
      assert.equal(f.guard.resourceReport().current.campaign.input, '2');
      await denied(f.turn(), 'CAMPAIGN_STOPPED');
      assert.deepEqual(f.guard.resourceReport().stop, stop);
      assert.equal(f.upstream.counts.length, 1);
    });
  }
});

test('C-T04: cancel and timeout with and without original usage', async t => {
  for (const timeout of [false, true]) {
    for (const observed of [false, true]) {
      await t.test(`timeout=${timeout}, usage=${observed}`, { timeout: 5000 }, async t => {
        const ready = Promise.withResolvers();
        const finished = Promise.withResolvers();
        const f = await fixture(t, {
          fault: (_id, reply) => {
            if (observed) wire(reply, usage(2));
            else ready.resolve();
          },
          afterObservation: async signal => {
            ready.resolve();
            if (!signal.aborted) await once(signal, 'abort');
          },
          audit: event => { if (event.event === 'completion') finished.resolve(); },
        });
        f.guard.openPhase(FIRST);
        const controller = new AbortController();
        const call = f.turn();
        const failure = assert.rejects(call.send(timeout
          ? AbortSignal.any([AbortSignal.timeout(750), controller.signal]) : controller.signal), { name: 'AbortError' });
        await ready.promise;
        if (!timeout) controller.abort();
        await failure;
        await finished.promise;
        const report = f.guard.resourceReport();
        assert.equal(report.stop?.reason, observed ? undefined : 'USAGE_UNKNOWN');
        assert.deepEqual(report.current.campaign.usageUnknown, observed ? [] : [call.id]);
        if (!observed) await denied(f.turn(), 'CAMPAIGN_STOPPED');
        assert.equal(f.upstream.counts.length, 1);
      });
    }
  }
});

test('C-T04: incomplete or unbound price evidence never opens the phase', async t => {
  const card = route(1).rateCard;
  for (const routeOverrides of [{ rateCard: undefined }, { rateCard: { ...card, account: 'different' } },
    { rateCard: { ...card, allFeesIncluded: false } }, { rateCard: { ...card, route: 'different' } },
    { family: 'ollama', localVerified: false, rateCard: undefined }]) {
    const local = routeOverrides.family === 'ollama';
    const phase = local ? LOCAL : FIRST;
    const f = await fixture(t, { phase, phaseLimits: local ? { ...BIG, costLimitPicoUsd: '0' } : BIG, routeOverrides });
    assert.throws(() => f.guard.openPhase(phase), /COST_UNAVAILABLE/);
    await denied(f.turn(phase), 'CAMPAIGN_STOPPED');
    assert.equal(f.upstream.counts.length, 0);
    assert.equal(f.guard.resourceReport().current.phases[phase].costStatus, 'UNAVAILABLE');
  }
});

test('C-T05: phase transition keeps dispatch and resource totals and outcomes', async t => {
  const f = await fixture(t, { second: true });
  f.guard.openPhase(FIRST);
  assert.equal((await f.turn().send()).status, 200);
  f.guard.recordOutcome('sample', 'SUCCESS');
  f.guard.openPhase(NEXT);
  assert.equal((await f.turn(NEXT, 'future').send()).status, 200);
  const report = f.guard.resourceReport();
  assert.equal(f.guard.snapshot().campaign, 2);
  assert.equal(report.current.campaign.input, '2');
  assert.deepEqual(report.outcomes, { sample: 'SUCCESS', future: 'OUTCOME UNKNOWN' });
});

test('C-T05: wrong destination/model and counter or audit failure close the gate', async t => {
  for (const [name, options, trip, expected] of [
    ['route', { proxyPort: 1 }, f => f.turn().send(), 'ROUTE_MISMATCH'],
    ['request model', {}, f => f.turn(FIRST, 'sample', { model: 'other' }).send(), 'MODEL_MISMATCH'],
    ['response model', { fault: (_id, response) => wire(response, { ...usage(1), model: 'other' }) },
      f => f.turn().send(), 'MODEL_MISMATCH'],
    ['trace', { audit: event => { if (event.event === 'admission') throw new Error('Broken sink'); } },
      f => f.turn().send(), 'TRACE_FAILURE'],
    ['counter mismatch', { readCampaignCount: count => count + 1 },
      f => f.turn().send(), 'COUNTER_FAILURE'],
    ['admission exception', { beforeAdmission: () => { throw new Error('Counter unavailable'); } },
      f => f.turn().send(), 'GUARD_FAILURE'],
  ]) {
    await t.test(name, async t => {
      const f = await fixture(t, options);
      f.guard.openPhase(FIRST);
      await trip(f);
      assert.equal(f.guard.snapshot().stopped, expected);
      if (name !== 'admission exception') await denied(f.turn(), 'CAMPAIGN_STOPPED');
      else assert.equal((await f.turn().send()).status, 500);
      assert.equal(f.upstream.counts.length, name === 'response model' ? 1 : 0);
    });
  }
});

test('C-T05: killed proxy retains audit and restart begins with no lease or listener', { timeout: 10_000 }, async t => {
  const dir = process.env.W11_CAMPAIGN_EVIDENCE;
  assert.ok(dir, 'Set W11_CAMPAIGN_EVIDENCE to a fresh checkout-local evidence directory');
  mkdirSync(dir, { recursive: true });
  const auditPath = resolve(dir, 'restart-audit.jsonl');
  const upstream = await witness(t);
  function worker() {
    const child = fork(resolve(__dirname, 'offline-proxy.cjs'));
    t.after(() => { if (child.connected) child.disconnect(); });
    return child;
  }
  async function command(child, message) {
    const reply = once(child, 'message');
    child.send(message);
    return (await reply)[0];
  }
  const grant = { mode: 'OFFLINE_ONLY', phase: FIRST,
    manifest: manifest(upstream.port), upstreamPort: upstream.port, auditPath };
  const first = startOfflineCampaign(grant);
  t.after(() => { if (first.connected) first.disconnect(); });
  const started = (await once(first, 'message'))[0];
  assert.equal(started.state, 'OPEN');
  const call = turn(started.port);
  assert.equal((await call.send()).status, 200);
  await command(first, { type: 'outcome', attempt: 'sample', outcome: 'SUCCESS' });
  assert.deepEqual((await command(first, { type: 'status' })).report.outcomes,
    { sample: 'SUCCESS', future: 'NOT RUN' });
  const exited = once(first, 'exit');
  first.kill('SIGKILL');
  await exited;
  assert.throws(() => startOfflineCampaign(grant), /grant is unavailable/);
  const restarted = worker();
  assert.deepEqual(await command(restarted, { type: 'status' }), { state: 'CLOSED' });
  await assert.rejects(turn(started.port, FIRST, 'future').send(), { code: 'ECONNREFUSED' });
  assert.deepEqual(upstream.counts, [call.id]);
  const prior = readFileSync(auditPath, 'utf8').trim().split('\n').map(line => JSON.parse(line));
  assert.deepEqual(prior.map(row => row.event), ['phase', 'admission', 'completion', 'outcome']);
  assert.equal(prior[2].id, call.id);
  assert.equal(prior[3].outcome, 'SUCCESS');
});

test('F02: controller process replacement rejects the old grant and its worker closes', { timeout: 10_000 }, async t => {
  const dir = process.env.W11_CAMPAIGN_EVIDENCE;
  assert.ok(dir);
  mkdirSync(dir, { recursive: true });
  const auditPath = resolve(dir, 'controller-restart-audit.jsonl');
  const upstream = await witness(t);
  function launch() {
    const child = fork(resolve(__dirname, 'campaign-process.cjs'));
    t.after(() => { if (child.connected) child.disconnect(); });
    return child;
  }
  async function request(child, message) {
    const answer = once(child, 'message');
    child.send(message);
    return (await answer)[0];
  }
  const first = launch();
  const hello = await request(first, { type: 'status' });
  assert.equal(hello.state, 'CLOSED');
  const oldGrant = { type: 'grant', session: hello.session, grant: {
    mode: 'OFFLINE_ONLY', phase: FIRST, manifest: manifest(upstream.port), upstreamPort: upstream.port, auditPath,
  } };
  const started = await request(first, oldGrant);
  assert.equal(started.state, 'OPEN');
  assert.equal((await turn(started.port).send()).status, 200);
  const prior = readFileSync(auditPath, 'utf8');
  const exited = once(first, 'exit');
  first.kill('SIGKILL');
  await exited;
  let refused = false;
  for (let retry = 0; retry < 40 && !refused; retry += 1) {
    refused = await new Promise((done, reject) => {
      const socket = connect(started.port, '127.0.0.1');
      socket.once('connect', () => { socket.destroy(); done(false); });
      socket.once('error', error => error.code === 'ECONNREFUSED' ? done(true) : reject(error));
    });
    if (!refused) await delay(50);
  }
  assert.ok(refused, 'Worker listener must close when its controller dies');
  const replacement = launch();
  const restarted = await request(replacement, { type: 'status' });
  assert.equal(restarted.state, 'CLOSED');
  assert.notEqual(restarted.session, hello.session);
  assert.deepEqual(await request(replacement, oldGrant), restarted);
  assert.deepEqual(await request(replacement, { type: 'status' }), restarted);
  await assert.rejects(turn(started.port, FIRST, 'future').send(), { code: 'ECONNREFUSED' });
  assert.equal(readFileSync(auditPath, 'utf8'), prior);
  assert.equal(upstream.counts.length, 1);
  t.diagnostic(JSON.stringify({ replacement: restarted.state, oldGrant: 'REJECTED', oldListener: 'ECONNREFUSED',
    upstream: upstream.counts.length }));
});

test('F03: unexpected provider errors stop even when valid usage was received', async t => {
  for (const status of [200, 401, 429, 503]) {
    await t.test(String(status), async t => {
      const f = await fixture(t, {
        fault: (_id, response) => {
          response.writeHead(status, status === 503 ? { 'Retry-After': '0' } : {});
          wire(response, { ...usage(2), error: { code: 'scripted', message: 'offline fault' } });
        },
      });
      f.guard.openPhase(FIRST);
      const failing = f.turn();
      assert.equal((await failing.send()).status, status);
      const { stop, current } = f.guard.resourceReport();
      assert.equal(stop.reason, 'UNEXPECTED_PROVIDER_ERROR');
      assert.equal(stop.dispatches, 1);
      assert.deepEqual(current.dispatches[failing.id].usage, { input: 2, output: 1 });
      assert.deepEqual(current.campaign.usageUnknown, []);
      await denied(f.turn(FIRST, 'future'), 'CAMPAIGN_STOPPED');
      assert.deepEqual(f.upstream.counts, [failing.id]);
    });
  }
});

test('F03: expected HTTP fault canary exemption is bound to attempt and status', async t => {
  const deadline = Date.now() + 10_000;
  const f = await fixture(t, {
    attempts: [
      { id: 'sample', phase: FIRST, strategy: 'E4', cap: 2, deadline, expectedProbeStatus: 503 },
      { id: 'future', phase: FIRST, strategy: 'E4', cap: 2, deadline },
    ],
    fault: (_id, response) => {
      response.writeHead(503);
      wire(response, usage(2));
    },
  });
  f.guard.openPhase(FIRST);
  assert.equal((await f.turn().send()).status, 503);
  assert.equal(f.guard.snapshot().stopped, null);
  assert.equal((await f.turn(FIRST, 'future').send()).status, 503);
  assert.equal(f.guard.snapshot().stopped, 'UNEXPECTED_PROVIDER_ERROR');
  assert.equal(f.upstream.counts.length, 2);
});

test('C-T06: frozen manifest order, cohort and relative deadlines', () => {
  const prepared = prepareManifest();
  const checkedIn = resolve(__dirname,
    '../../document/agent-report/dev-note/W11-e2e-evaluation/l02-c/runtime-manifest.json');
  assert.equal(readFileSync(checkedIn, 'utf8').replaceAll('\r\n', '\n'), serializedManifest(prepared));
  assert.deepEqual(prepared.canaries.map(row => row.id),
    Array.from({ length: 15 }, (_, index) => 'T06-SOL-' + String(index + 1).padStart(2, '0')));
  assert.equal(prepared.canaries.reduce((sum, row) => sum + row.maxHttpDispatches, 0), 252);
  assert.equal(prepared.productAttempts.length, 120);
  assert.equal(new Set(prepared.productAttempts.map(row => row.id)).size, 120);
  assert.equal(prepared.productAttempts.reduce((sum, row) => sum + row.maxHttpDispatches, 0), 1344);
  assert.equal(prepared.productAttempts.filter(row => row.fixture === 'C12' && row.configuration !== 'E3').length, 12);
  assert.equal(prepared.productAttempts.filter(row => row.fixture === 'C12' && row.configuration === 'E3').length, 3);
  assert.equal(prepared.liveAuthorized, false);
  assert.equal(prepared.matched, 'DEFERRED');
  assert.deepEqual(attemptDeadlines(1234), { compute: 56234, execution: 61234 });
});

test('C-T06: Sol sequence opens only the next locked attempt through the controller', { timeout: 5000 }, async t => {
  const dir = process.env.W11_CAMPAIGN_EVIDENCE;
  assert.ok(dir);
  mkdirSync(dir, { recursive: true });
  const auditPath = resolve(dir, 'sol-sequence-audit.jsonl');
  const upstream = await witness(t);
  const binding = bindOfflineSolSequence({ campaign: CAMPAIGN, route: route(upstream.port) });
  assert.equal(binding.attempts.length, 15);
  assert.equal(binding.attempts.reduce((sum, row) => sum + row.cap, 0), 252);

  const controller = fork(resolve(__dirname, 'campaign-process.cjs'));
  t.after(() => { if (controller.connected) controller.disconnect(); });
  let session;
  async function request(message) {
    const result = once(controller, 'message');
    controller.send({ session, ...message });
    return (await result)[0];
  }
  ({ session } = await request({ type: 'status' }));
  const started = await request({ type: 'grant', grant: {
    mode: 'OFFLINE_ONLY', phase: FIRST, manifest: binding, upstreamPort: upstream.port, auditPath,
  } });
  assert.equal(started.state, 'OPEN');
  const [first, second, third, fourth] = binding.attempts.map(row => row.id);
  const call = id => turn(started.port, FIRST, id);
  await denied(call(first), 'ATTEMPT_NOT_OPEN');
  const accepted = [];
  const dispatched = [];
  for (const [current, next] of [[first, second], [second, third]]) {
    const acceptedAt = Date.now();
    accepted.push(acceptedAt);
    assert.equal((await request({ type: 'open-attempt', attempt: current, acceptedAt })).state, 'ATTEMPT_OPEN');
    await denied(call(next), 'ATTEMPT_NOT_OPEN');
    const sent = call(current);
    assert.equal((await sent.send()).status, 200);
    dispatched.push(sent.id);
    assert.equal((await request({ type: 'outcome', attempt: current, outcome: 'SUCCESS' })).state, 'RECORDED');
    await denied(call(current), 'ATTEMPT_NOT_OPEN');
  }
  assert.deepEqual(upstream.counts, dispatched);
  const { report } = await request({ type: 'status' });
  assert.deepEqual(Object.values(report.outcomes), ['SUCCESS', 'SUCCESS', ...Array(13).fill('NOT RUN')]);
  assert.equal((await request({ type: 'open-attempt', attempt: fourth, acceptedAt: Date.now() })).state, 'CLOSED');
  await assert.rejects(call(third).send(), { code: 'ECONNREFUSED' });
  assert.deepEqual(upstream.counts, dispatched);
  const audit = readFileSync(auditPath, 'utf8').trim().split('\n').map(line => JSON.parse(line));
  assert.deepEqual(audit.filter(row => row.event === 'attempt-open').map(row =>
    [row.attempt, row.acceptedAt, row.deadline]), [first, second].map((id, index) =>
    [id, accepted[index], attemptDeadlines(accepted[index]).compute]));
  assert.equal(audit.at(-1).reason, 'WORKER_FAILURE');
});

test('C-T06: Sol sequence waits for completion and stops on a failed outcome', async () => {
  const binding = bindOfflineSolSequence({ campaign: CAMPAIGN, route: route(19081) });
  const guard = new CampaignGuard(binding);
  guard.openPhase(FIRST);
  const [first, second, third] = binding.attempts.map(row => row.id);
  guard.openAttempt(first, Date.now());
  assert.equal(guard.admit({ campaign: CAMPAIGN, phase: FIRST, attempt: first, id: 'in-flight', model: MODEL,
    upstream: route(19081) }, () => false, () => {}), null);
  assert.throws(() => guard.recordOutcome(first, 'SUCCESS'), /Invalid attempt outcome/);
  assert.throws(() => guard.openAttempt(second, Date.now()), /Sequential attempt is unavailable/);
  guard.observe('in-flight', usage(1), { attempt: first, status: 200 });
  guard.recordOutcome(first, 'SUCCESS');
  guard.openAttempt(second, Date.now());
  guard.recordOutcome(second, 'FAILED');
  assert.throws(() => guard.openAttempt(third, Date.now()), /Sequential attempt is unavailable/);
  assert.equal(guard.snapshot().stopped, 'CANARY_OUTCOME_MISMATCH');
  assert.equal(guard.resourceReport().outcomes[second], 'FAILED');
});

test('C-T06: Sol owner estimate prices cache usage and separates billing', async t => {
  const lock = require('../../document/agent-report/dev-note/W11-e2e-evaluation/l02-c/sol-t06-runtime-lock.json');
  const upstream = await witness(t, (_id, reply) => wire(reply, {
    model: lock.historicalResponseModel,
    usage: { prompt_tokens: 10, completion_tokens: 2, cached_tokens: 4, cache_creation_input_tokens: 3 },
  }));
  const solRoute = {
    id: lock.route.localConfiguredBaseSha256, account: lock.route.configuredGateway.connectionSha256,
    host: '127.0.0.1', port: upstream.port, family: lock.family,
    model: lock.requestModel, responseModel: lock.historicalResponseModel,
  };
  assert.throws(() => bindOfflineSolSequence({ campaign: CAMPAIGN, applyOwnerEstimate: true,
    route: { ...solRoute, account: 'wrong-account' } }), /not bound to this route/);
  const binding = bindOfflineSolSequence({ campaign: CAMPAIGN, route: solRoute, applyOwnerEstimate: true });
  const guard = new CampaignGuard(binding);
  const proxyPort = await listen(createCampaignProxy(guard, upstream.port), t);
  guard.openPhase(FIRST);
  const attempt = binding.attempts[0].id;
  guard.openAttempt(attempt, Date.now());
  const call = turn(proxyPort, FIRST, attempt, { model: solRoute.model });
  assert.equal((await call.send()).status, 200);
  let report = guard.resourceReport().current;
  assert.equal(report.campaign.estimatedPicoUsd, '41400000');
  assert.equal(report.campaign.includesOwnerEstimate, true);
  assert.equal(report.campaign.billedPicoUsd, '0');
  assert.deepEqual(report.dispatches[call.id].usage, { input: 10, output: 2, cachedInput: 4, cacheWrite: 3 });
  guard.bill(call.id, solRoute.account, '12500000');
  report = guard.resourceReport().current;
  assert.equal(report.campaign.observedPicoUsd, '12500000');
  assert.equal(report.campaign.estimatedPicoUsd, '0');

  for (const [id, usage, expected] of [
    ['missing-cache', { prompt_tokens: 10, completion_tokens: 2 }, '70000000'],
    ['uncached', { prompt_tokens: 10, completion_tokens: 2, cached_tokens: 0, cache_creation_input_tokens: 0 },
      '40000000'],
    ['invalid', { prompt_tokens: 10, completion_tokens: 2, cached_tokens: 8, cache_creation_input_tokens: 3 }, null],
  ]) {
    assert.equal(guard.admit({ campaign: CAMPAIGN, phase: FIRST, attempt, id, model: solRoute.model,
      upstream: solRoute }, () => false, () => {}), null);
    guard.observe(id, { model: solRoute.responseModel, usage }, { attempt, status: 200 });
    assert.equal(guard.resourceReport().current.dispatches[id].estimatedPicoUsd, expected);
  }
  assert.equal(guard.snapshot().stopped, 'USAGE_CONFLICT');
});

test('C-T06: paired guard transport on the locked E3/E4 offline IDs', { timeout: 5000 }, async t => {
  const fixtureId = 'C01';
  const prepared = prepareManifest();
  assert.equal(prepared.fixture, fixtureId);
  const e3 = prepared.canaries.find(row => row.configuration === 'E3').id;
  const e4 = prepared.canaries.find(row => row.configuration === 'E4').id;
  const acceptedAt = Date.now();
  const both = Promise.withResolvers();
  const rows = new Map();
  const spans = new Map();
  const upstream = await witness(t, async (id, reply) => {
    const group = rows.get(id);
    const samples = spans.get(group);
    const span = { start: process.hrtime.bigint() };
    samples.push(span);
    if (group === e4) {
      if (samples.length === 2) both.resolve();
      await both.promise;
    }
    span.end = process.hrtime.bigint();
    wire(reply, usage(1));
  });
  const bound = bindOfflinePhase(prepared, { campaign: CAMPAIGN, phase: FIRST, route: route(upstream.port),
    accepted: new Map([[e3, acceptedAt], [e4, acceptedAt]]) });
  const guard = new CampaignGuard(bound);
  guard.openPhase(FIRST);
  const port = await listen(createCampaignProxy(guard, upstream.port), t);
  function children(id) {
    spans.set(id, []);
    return ['Planner', 'Critic'].map(role => {
      const child = turn(port, FIRST, id, { model: MODEL, fixture: fixtureId, role });
      rows.set(child.id, id);
      return child;
    });
  }
  for (const child of children(e3)) assert.equal((await child.send()).status, 200);
  assert.deepEqual((await Promise.all(children(e4).map(child => child.send()))).map(row => row.status), [200, 200]);
  const [serialFirst, serialSecond] = spans.get(e3);
  const [parallelFirst, parallelSecond] = spans.get(e4);
  assert.ok(serialFirst.end <= serialSecond.start);
  assert.ok(parallelFirst.end > parallelSecond.start && parallelSecond.end > parallelFirst.start);
  assert.deepEqual(guard.snapshot().attempts, { [e3]: 2, [e4]: 2 });
  assert.equal(upstream.counts.length, 4);
});

test('C-T06: proxy denies at the 55s cutoff and keeps the 60s terminal window separate', async t => {
  const acceptedAt = Date.now();
  let now = acceptedAt + 54_999;
  const f = await fixture(t, { acceptedAt, clock: () => now });
  f.guard.openPhase(FIRST);
  assert.equal((await f.turn().send()).status, 200);
  now += 1;
  await denied(f.turn(), 'DEADLINE');
  assert.equal(f.upstream.counts.length, 1);
  assert.equal(attemptDeadlines(acceptedAt).execution - now, 5000);
});
