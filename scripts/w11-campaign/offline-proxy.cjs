'use strict';

const { CampaignGuard, createCampaignProxy } = require('./guard.cjs');
const { appendFileSync } = require('node:fs');

// Launched by a controller over private IPC. A new process has no authority
// to forward until it receives a fresh offline grant. Audit JSONL is write-only
// from the worker and is never used to resume or recreate a grant.
if (!process.send) throw new Error('Offline proxy requires its controller');
let server;
let guard;
process.on('disconnect', () => process.exit(0));
process.on('message', async message => {
  try {
    if (message.type === 'status') {
      process.send(guard ? {
        state: server?.listening && !guard.snapshot().stopped ? 'OPEN' : 'CLOSED',
        report: guard.resourceReport(),
      } : { state: 'CLOSED' });
      return;
    }
    if (message.type === 'outcome' && guard) {
      guard.recordOutcome(message.attempt, message.outcome);
      process.send({ state: 'RECORDED' });
      return;
    }
    if (message.type === 'open-attempt' && guard) {
      guard.openAttempt(message.attempt, message.acceptedAt);
      process.send({ state: 'ATTEMPT_OPEN' });
      return;
    }
    if (message.type !== 'offline-grant' || guard || message.mode !== 'OFFLINE_ONLY'
      || message.manifest.dispatchOnly || !message.manifest.resources) {
      process.send({ state: 'CLOSED' });
      return;
    }
    guard = new CampaignGuard(message.manifest, {
      audit: record => appendFileSync(message.auditPath, JSON.stringify(record) + '\n'),
    });
    server = createCampaignProxy(guard, message.upstreamPort);
    server.on('error', () => process.exit(1));
    guard.openPhase(message.phase);
    server.listen(0, '127.0.0.1', () => process.send({ state: 'OPEN', port: server.address().port }));
  } catch {
    guard?.stop('WORKER_FAILURE');
    server?.closeAllConnections();
    server?.close();
    process.send({ state: 'CLOSED' });
  }
});
