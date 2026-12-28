'use strict';

const { fork } = require('node:child_process');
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
