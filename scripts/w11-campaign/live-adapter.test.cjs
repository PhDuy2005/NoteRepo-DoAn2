'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const { startLiveCampaign, inspectLiveBinding } = require('./live-adapter.cjs');
const { createHash } = require('node:crypto');
const { prepareManifest } = require('./manifest.cjs');
const { createRehearsalBridge } = require('./rehearsal-bridge.cjs');
const http = require('node:http');
const { once } = require('node:events');
const { writeFileSync, mkdirSync } = require('node:fs');
const { resolve } = require('node:path');

test('live receiver rejects self-asserted authorization and containment', () => {
  let readCredential = false;
  const grant = { liveAuthorized: true, containmentVerified: true,
    get credential() { readCredential = true; return 'unused'; } };
  assert.throws(() => startLiveCampaign(grant), /AUTHORIZATION_MISSING/);
  assert.equal(readCredential, false);
});

test('offline bridge forwards only after fixture publishes its loopback port', async t => {
  const dir = process.env.W11_CAMPAIGN_EVIDENCE;
  assert.ok(dir);
  mkdirSync(dir, { recursive: true });
  const file = resolve(dir, 'fixture-port');
  const fixture = http.createServer((req, res) => { req.resume(); res.end('{"fixture":true}'); });
  const bridge = createRehearsalBridge(file);
  t.after(() => { fixture.close(); bridge.close(); });
  fixture.listen(0, '127.0.0.1');
  bridge.listen(0, '127.0.0.1');
  await Promise.all([once(fixture, 'listening'), once(bridge, 'listening')]);
  const send = () => new Promise((resolveResult, reject) => {
    const req = http.request({ host: '127.0.0.1', port: bridge.address().port,
      path: '/v1/chat/completions', method: 'POST' }, res => {
      res.resume(); res.on('end', () => resolveResult(res.statusCode));
    });
    req.on('error', reject); req.end('{}');
  });
  assert.equal(await send(), 503);
  writeFileSync(file, String(fixture.address().port));
  assert.equal(await send(), 200);
});


test('prospective binding checks lock, authorization, route and policy without reading credentials', () => {
  const root = resolve(__dirname, '../..');
  const hash = value => createHash('sha256').update(value).digest('hex');
  const h = 'a'.repeat(64);
  const lock = { phase: 'T06-OPENAI', attempts: [{ id: 'T06-SOL-01' }],
    workingTreeSnapshotStatus: 'UNCOMMITTED_WORKING_TREE', workingTreeSourceSha256Lf: prepareManifest().sourceSha256Lf,
    requestModel: 'fixture-model', route: { account: 'fixture', effectiveUpstream: 'fixture',
      verifiedRateCard: { fixture: true }, localConfiguredBaseSha256: hash('http://127.0.0.1:1234/v1'),
      configuredGateway: { connectionSha256: h } },
    binding: { effectivePolicySha256: h, effectivePromptToolSchemaSha256: h } };
  const lockSha256 = hash(JSON.stringify(lock));
  const binding = { lockSha256, authorization: { decision: 'APPROVED', phase: 'T06-OPENAI',
    attempt: 'T06-SOL-01', lockSha256 }, route: { host: '127.0.0.1', port: 1234,
    model: 'fixture-model', account: 'fixture', configuredBaseSha256: h, connectionSha256: h },
    policySha256: h, wireContractSha256: h, credentialEnv: 'W11_FIXTURE_TOKEN' };
  assert.equal(inspectLiveBinding(root, lock, binding).executionReady, false);
  const incomplete = structuredClone(lock);
  delete incomplete.workingTreeSourceSha256Lf['scripts/w11.ps1'];
  assert.throws(() => inspectLiveBinding(root, incomplete, binding), /Incomplete source binding/);
  assert.throws(() => startLiveCampaign({ root, lock, binding }), /OS egress containment/);
  assert.throws(() => inspectLiveBinding(root, lock, { ...binding, authorization: null }), /AUTHORIZATION/);
  assert.throws(() => inspectLiveBinding(root, lock, { ...binding,
    route: { ...binding.route, model: 'wrong' } }), /ROUTE_OR_POLICY/);
  assert.throws(() => inspectLiveBinding(root, lock, { ...binding, lockSha256: 'b'.repeat(64) }), /AUTHORIZATION/);
  assert.throws(() => inspectLiveBinding(root, lock, { ...binding,
    route: { ...binding.route, port: 1235 } }), /ROUTE_OR_POLICY/);
  assert.throws(() => inspectLiveBinding(root, lock, { ...binding,
    route: { ...binding.route, account: 'other' } }), /ROUTE_OR_POLICY/);
  assert.throws(() => inspectLiveBinding(root, lock, { ...binding,
    route: { ...binding.route, connectionSha256: 'b'.repeat(64) } }), /ROUTE_OR_POLICY/);
});
