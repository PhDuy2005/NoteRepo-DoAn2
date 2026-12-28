'use strict';

const { fork } = require('node:child_process');
const { randomUUID } = require('node:crypto');
const { resolve } = require('node:path');

const usedCampaigns = new Set();

function startOfflineCampaign(grant) {
  const id = grant.manifest.campaign;
  if (grant.mode !== 'OFFLINE_ONLY' || usedCampaigns.has(id)) {
    throw new Error('Offline campaign grant is unavailable');
  }
  // Consume the grant before creating a process. A crash or failed startup
  // does not authorize a replacement for this campaign.
  usedCampaigns.add(id);
  const worker = fork(resolve(__dirname, 'offline-proxy.cjs'));
  worker.send({ ...grant, type: 'offline-grant' });
  return worker;
}

module.exports = { startOfflineCampaign };

if (require.main === module) {
  if (!process.send) throw new Error('Offline controller requires a grant issuer');
  const session = randomUUID();
  let worker;
  process.on('disconnect', () => process.exit(0));
  process.on('message', message => {
    if (message.type === 'status') {
      if (worker?.connected) {
        worker.once('message', result => process.send({ ...result, session }));
        worker.send({ type: 'status' });
      } else {
        process.send({ state: 'CLOSED', session });
      }
      return;
    }
    if (message.type !== 'grant' || message.session !== session || worker) {
      process.send({ state: 'CLOSED', session });
      return;
    }
    try {
      worker = startOfflineCampaign(message.grant);
      worker.once('message', result => process.send({ ...result, session }));
    } catch {
      process.send({ state: 'CLOSED', session });
    }
  });
}
