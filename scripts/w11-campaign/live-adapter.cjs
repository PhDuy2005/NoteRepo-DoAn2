'use strict';

const { createHash } = require('node:crypto');
const { readFileSync } = require('node:fs');
const { resolve, relative, isAbsolute } = require('node:path');
const { prepareManifest } = require('./manifest.cjs');

// Read-only preparation does not confer dispatch authority. All locked sources
// are checked before any later authorization mechanism may be considered.
function inspectLivePreparation(root, lock) {
  if (!lock || lock.phase !== 'T06-OPENAI' || lock.attempts?.[0]?.id !== 'T06-SOL-01'
    || lock.workingTreeSnapshotStatus !== 'UNCOMMITTED_WORKING_TREE'
    || !lock.workingTreeSourceSha256Lf || Object.keys(lock.workingTreeSourceSha256Lf).length === 0) {
    throw new Error('Invalid Sol runtime lock');
  }
  const base = resolve(root);
  if (base !== resolve(__dirname, '../..')) throw new Error('Invalid source root');
  const required = Object.keys(prepareManifest().sourceSha256Lf).sort();
  if (JSON.stringify(Object.keys(lock.workingTreeSourceSha256Lf).sort()) !== JSON.stringify(required)) {
    throw new Error('Incomplete source binding');
  }
  for (const [name, expected] of Object.entries(lock.workingTreeSourceSha256Lf)) {
    const path = resolve(base, name);
    const rel = relative(base, path);
    if (rel.startsWith('..') || isAbsolute(rel) || !/^[a-f0-9]{64}$/.test(expected)) {
      throw new Error('Invalid source binding');
    }
    const normalized = readFileSync(path, 'utf8').replaceAll('\r\n', '\n');
    if (createHash('sha256').update(normalized).digest('hex') !== expected) {
      throw new Error(`Source binding mismatch: ${name}`);
    }
  }
  return Object.freeze({ phase: lock.phase, attempt: lock.attempts[0].id,
    liveAuthorized: false, isolation: 'NOT VERIFIED' });
}

// Validate prospective bindings without opening sockets or reading credentials.
// This inspection is not an authorization or an isolation attestation.
function inspectLiveBinding(root, lock, binding) {
  inspectLivePreparation(root, lock);
  const sha = value => typeof value === 'string' && /^[a-f0-9]{64}$/.test(value);
  if (!binding?.authorization || binding.authorization.decision !== 'APPROVED'
      || binding.authorization.phase !== 'T06-OPENAI'
      || binding.authorization.attempt !== 'T06-SOL-01'
      || !sha(binding.authorization.lockSha256)
      || binding.authorization.lockSha256 !== binding.lockSha256
      || binding.lockSha256 !== createHash('sha256').update(JSON.stringify(lock)).digest('hex')) {
    throw new Error('AUTHORIZATION_MISSING_OR_UNBOUND');
  }
  const route = binding.route;
  if (!route || route.host !== '127.0.0.1' || !Number.isInteger(route.port)
      || route.port < 1 || route.port > 65535 || route.model !== lock.requestModel
      || typeof route.account !== 'string' || !route.account.trim()
      || route.account !== lock.route?.account || !lock.route?.effectiveUpstream
      || !lock.route?.verifiedRateCard
      || createHash('sha256').update(`http://${route.host}:${route.port}/v1`).digest('hex')
        !== lock.route?.localConfiguredBaseSha256
      || !sha(route.connectionSha256)
      || route.connectionSha256 !== lock.route?.configuredGateway?.connectionSha256
      || !sha(binding.policySha256) || !sha(binding.wireContractSha256)
      || binding.policySha256 !== lock.binding?.effectivePolicySha256
      || binding.wireContractSha256 !== lock.binding?.effectivePromptToolSchemaSha256
      || typeof binding.credentialEnv !== 'string' || !/^[A-Z][A-Z0-9_]{2,127}$/.test(binding.credentialEnv)) {
    throw new Error('ROUTE_OR_POLICY_UNVERIFIED');
  }
  return Object.freeze({ phase: 'T06-OPENAI', attempt: 'T06-SOL-01',
    account: route.account, model: route.model, host: route.host, port: route.port,
    credentialEnv: binding.credentialEnv, authorization: 'DECLARED_NOT_VERIFIED',
    containment: 'NOT VERIFIED', executionReady: false });
}

// This receiver intentionally has no injectable attestation callback. Until a
// native containment verifier exists, caller-provided claims cannot authorize
// a worker or cause credentials to be read.
function startLiveCampaign(request) {
  if (!request?.binding?.authorization) {
    throw new Error('AUTHORIZATION_MISSING_OR_UNBOUND');
  }
  inspectLiveBinding(request.root, request.lock, request.binding);
  throw new Error('LIVE_UNAVAILABLE: OS egress containment has not been verified');
}

module.exports = { inspectLivePreparation, inspectLiveBinding, startLiveCampaign };
