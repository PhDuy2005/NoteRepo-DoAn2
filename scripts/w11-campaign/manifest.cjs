'use strict';

const { createHash } = require('node:crypto');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { CAMPAIGN_CAP, PHASE_CAPS, STRATEGY_CAPS, LIMITS } = require('./guard.cjs');

const ROOT = resolve(__dirname, '../..');
const NOTE = 'document/agent-report/dev-note/W11-e2e-evaluation';
const JAVA = 'BE/EduMate/EduMate/src';
const EVAL = JAVA + '/test/java/com/uit/se/doan2/edumate';
const CANARY = NOTE + '/t00/canary-manifest.json';
const PRODUCT = NOTE + '/t06-t07/comparative-manifest.json';
const LEDGER = NOTE + '/p43-product/run-ledger.jsonl';
const CONFIG = JAVA + '/main/resources/application.yml';
const COMPUTE_MS = 55_000;
const EXECUTION_MS = 60_000;

function read(path) {
  return readFileSync(resolve(ROOT, path), 'utf8').replaceAll('\r\n', '\n');
}

function fingerprint(path) {
  return createHash('sha256').update(read(path)).digest('hex');
}

function thresholds(id) {
  const [tokenLimit, costLimit] = LIMITS[id];
  return { tokenLimit, costLimitPicoUsd: String(costLimit) };
}

function prepareManifest() {
  const canary = JSON.parse(read(CANARY));
  const matrix = JSON.parse(read(PRODUCT));
  const product = read(LEDGER).trim().split('\n').map(line => JSON.parse(line));
  const sources = [
    CANARY, PRODUCT, LEDGER, ...Object.keys(canary.sourceSha256AtDesignRevision),
    EVAL + '/W11ComparativeTest.java', EVAL + '/W11Phase2FaultTest.java', CONFIG,
  ];
  const canaries = canary.attempts.map(row => ({ ...row, status: 'NOT RUN' }));
  const productAttempts = product.map(({ id, fixture, configuration, repetition, cohort }, index) => ({
    ordinal: index + 1, id, fixture, configuration, repetition, cohort,
    maxHttpDispatches: STRATEGY_CAPS[configuration], status: 'NOT RUN',
  }));
  const publishedOrder = matrix.cells.filter(row => row.requestedBudget === 'product').map(row => row.id);
  if (JSON.stringify(productAttempts.map(row => row.id)) !== JSON.stringify(publishedOrder)) {
    throw new Error('Product ledger order no longer matches the locked manifest');
  }
  if (!read(CONFIG).includes('${PLANNING_STRATEGY:WORKFLOW}')) {
    throw new Error('Production strategy default differs from W11 scope');
  }
  return {
    schema: 1, mode: 'OFFLINE_ONLY', live: 'NOT RUN', liveAuthorized: false,
    executionReady: false, matched: 'DEFERRED', defaultStrategy: 'WORKFLOW',
    computeMs: COMPUTE_MS, executionMs: EXECUTION_MS, seed: matrix.seed,
    routeAccountBinding: 'NOT VERIFIED', cost: 'UNAVAILABLE', ollama: 'NOT CONFIGURED',
    oracle: canary.oracle, fixture: canary.fixture, model: canary.requestModel,
    nativeOptions: canary.nativeOptions, campaignCap: CAMPAIGN_CAP, resources: thresholds('campaign'),
    phases: [...PHASE_CAPS].map(([id, cap]) => ({ id, cap, resources: thresholds(id) })),
    canaries, productAttempts,
    sourceSha256Lf: Object.fromEntries([...new Set(sources)].map(path => [path, fingerprint(path)])),
  };
}

function attemptDeadlines(acceptedAt) {
  if (!Number.isSafeInteger(acceptedAt) || !Number.isSafeInteger(acceptedAt + EXECUTION_MS)) {
    throw new TypeError('Invalid acceptedAt');
  }
  return { compute: acceptedAt + COMPUTE_MS, execution: acceptedAt + EXECUTION_MS };
}

function bindOfflinePhase(prepared, { campaign, phase, route, accepted }) {
  if (prepared.mode !== 'OFFLINE_ONLY' || prepared.liveAuthorized !== false || route.host !== '127.0.0.1') {
    throw new Error('Expected an offline loopback binding');
  }
  const rows = { 'T06-OPENAI': prepared.canaries, 'T07-PRODUCT': prepared.productAttempts }[phase];
  if (!rows || accepted.size === 0 || [...accepted.keys()].some(id => !rows.some(row => row.id === id))) {
    throw new Error('Unknown offline attempt binding');
  }
  return {
    campaign, cap: prepared.campaignCap, model: route.model, resources: prepared.resources,
    phases: [{ ...prepared.phases.find(row => row.id === phase), route }],
    attempts: rows.filter(row => accepted.has(row.id)).map(row => ({
      id: row.id, phase, strategy: row.configuration, cap: row.maxHttpDispatches,
      deadline: attemptDeadlines(accepted.get(row.id)).compute,
    })),
  };
}

function serializedManifest(prepared) {
  // Keep the locked rows readable and diffable, one attempt per line.
  const { canaries, productAttempts, ...metadata } = prepared;
  const list = rows => '[\n' + rows.map(row => '    ' + JSON.stringify(row)).join(',\n') + '\n  ]';
  return JSON.stringify(metadata, null, 2).slice(0, -2)
    + ',\n  "canaries": ' + list(canaries) + ',\n  "productAttempts": ' + list(productAttempts) + '\n}\n';
}

if (require.main === module) process.stdout.write(serializedManifest(prepareManifest()));
module.exports = { prepareManifest, bindOfflinePhase, serializedManifest, attemptDeadlines };
