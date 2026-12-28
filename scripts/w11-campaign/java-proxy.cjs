'use strict';

const { createInterface } = require('node:readline');
const { once } = require('node:events');
const { CampaignGuard, createCampaignProxy, STRATEGY_CAPS } = require('./guard.cjs');

async function run() {
  const [port, attempt, strategy, model] = process.argv.slice(2);
  const phase = 'T06-OPENAI';
  const campaign = 'java-loopback';
  const resources = { tokenLimit: 10_000, costLimitPicoUsd: '100000' };
  const route = {
    id: 'java-loopback-fixture', host: '127.0.0.1', port: Number(port), account: 'fixture', model,
    family: 'openai-compatible',
    rateCard: { route: 'java-loopback-fixture', account: 'fixture', model, allFeesIncluded: true,
      inputMicroUsdPerMillion: 1, outputMicroUsdPerMillion: 1, fixedFeePicoUsd: '0' },
  };
  const ingress = [];
  const audit = [];
  const cap = STRATEGY_CAPS[strategy];
  const guard = new CampaignGuard({
    campaign, cap: 20, model, resources, phases: [{ id: phase, cap: 20, resources, route }],
    attempts: [{ id: attempt, phase, strategy, cap, deadline: Date.now() + 55_000 }],
  }, { audit: record => audit.push(record) });
  guard.openPhase(phase);
  const server = createCampaignProxy(guard, Number(port));
  server.prependListener('request', request => ingress.push(request.headers['x-dispatch-id']));
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  process.stdout.write(server.address().port + '\n');
  const commands = createInterface({ input: process.stdin });
  for await (const command of commands) {
    if (command !== 'report') throw new Error('Unknown proxy fixture command');
    process.stdout.write(JSON.stringify({ ingress, audit, counts: guard.snapshot(), ...guard.resourceReport() }) + '\n');
  }
  server.close();
  server.closeAllConnections();
}

run().catch(error => { console.error(error); process.exitCode = 1; });
