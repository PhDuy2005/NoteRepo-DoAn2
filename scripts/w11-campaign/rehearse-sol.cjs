'use strict';

// Offline-only integration rehearsal. The fixture bridge and the guard die
// with this controller; no gateway credential is read or forwarded.
const { spawn } = require('node:child_process');
const { randomUUID } = require('node:crypto');
const { once } = require('node:events');
const { existsSync, mkdirSync, readFileSync, writeFileSync, appendFileSync, readdirSync } = require('node:fs');
const { resolve } = require('node:path');
const { CampaignGuard, createCampaignProxy } = require('./guard.cjs');
const { bindOfflineSolSequence } = require('./manifest.cjs');
const { createRehearsalBridge } = require('./rehearsal-bridge.cjs');

async function run() {
  const [runId, mysqlBin, guardDir] = process.argv.slice(2);
  if (!/^[a-zA-Z0-9_-]+$/.test(runId || '') || !mysqlBin || !guardDir
    || !existsSync(resolve(guardDir, 'W11NetworkGuard.class'))) {
    throw new Error('Expected run ID, MySQL bin and compiled offline JVM guard');
  }
  const root = resolve(__dirname, '../..');
  const evidence = resolve(root, '.tmp/evidence/w11', runId + '-controller');
  const target = resolve(root, '.tmp/evidence/w11', runId, 'app_test');
  if (existsSync(evidence) || existsSync(resolve(root, '.tmp/evidence/w11', runId))) {
    throw new Error('Run directories already exist');
  }
  mkdirSync(evidence, { recursive: true });
  const bridge = createRehearsalBridge(resolve(target, 'native-upstream-port'));
  bridge.listen(0, '127.0.0.1');
  await once(bridge, 'listening');
  const campaign = 'rehearsal-' + randomUUID();
  const model = 'cx/gpt-6.2-sol';
  const route = { id: 'offline-fixture', account: 'offline-fixture', model,
    host: '127.0.0.1', port: bridge.address().port, family: 'openai-compatible',
    rateCard: { route: 'offline-fixture', account: 'offline-fixture', model, allFeesIncluded: true,
      inputMicroUsdPerMillion: 1, outputMicroUsdPerMillion: 1, fixedFeePicoUsd: '0' } };
  const manifest = bindOfflineSolSequence({ campaign, route });
  const guard = new CampaignGuard(manifest, { audit: row => appendFileSync(resolve(evidence, 'audit.jsonl'),
    JSON.stringify(row) + '\n') });
  guard.openPhase('T06-OPENAI');
  const proxy = createCampaignProxy(guard, route.port);
  proxy.listen(0, '127.0.0.1');
  await once(proxy, 'listening');
  const env = Object.fromEntries(['SystemRoot', 'WINDIR', 'PATH', 'PATHEXT', 'COMSPEC', 'TEMP', 'TMP',
    'USERPROFILE', 'LOCALAPPDATA', 'APPDATA', 'JAVA_HOME', 'GRADLE_USER_HOME', 'PROCESSOR_IDENTIFIER']
    .filter(name => process.env[name] !== undefined).map(name => [name, process.env[name]]));
  Object.assign(env, { W11_EXTERNAL_REHEARSAL: '1', W11_INSTALL_REHEARSAL_GUARD: '1', W11_EXTERNAL_MODEL: model,
    W11_EXTERNAL_CAMPAIGN: campaign, W11_EXTERNAL_GUARD_URL: `http://127.0.0.1:${proxy.address().port}/v1`,
    W11_OFFLINE_JVM_GUARD_DIR: resolve(guardDir), W11_OFFLINE_PROXY_PORT: String(proxy.address().port),
    W11_OFFLINE_DATABASE_PORT: '13411' });
  const child = spawn('powershell.exe', ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-File',
    resolve(root, 'scripts/w11.ps1'), '-Run', runId, '-Bin', mysqlBin, '-Suite', 'Comparative',
    '-Probe', 'C01-E2'], { cwd: root, env, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] });
  child.stdout.on('data', data => appendFileSync(resolve(evidence, 'runner.log'), data));
  child.stderr.on('data', data => appendFileSync(resolve(evidence, 'runner.err'), data));
  let opened = false;
  const timer = setInterval(() => {
    const accepted = resolve(target, 'native-accepted.json');
    if (opened || !existsSync(accepted)) return;
    try {
      const data = JSON.parse(readFileSync(accepted, 'utf8'));
      guard.openAttempt('T06-SOL-01', Date.parse(data.wallBeforeEnqueue));
      writeFileSync(resolve(target, 'native-accepted.ack'), 'ACK\n', { flag: 'wx' });
      opened = true;
    } catch (error) {
      guard.stop('ACCEPTANCE_FAILURE');
      // Let the fixture's bounded ACK wait fail naturally so w11.ps1 can
      // execute its MySQL cleanup; killing PowerShell leaves descendants.
      appendFileSync(resolve(evidence, 'controller-error.log'), error.message + '\n');
    }
  }, 50);
  const [code] = await once(child, 'exit');
  clearInterval(timer);
  let verification = 'FAIL';
  try {
    if (code !== 0 || !opened || guard.snapshot().stopped) throw new Error('Runner or guard failed');
    const files = readdirSync(resolve(target, 'xml')).filter(name => /W11ComparativeTest\.xml$/.test(name));
    if (files.length !== 1) throw new Error('Missing comparative XML');
    const xml = readFileSync(resolve(target, 'xml', files[0]), 'utf8');
    if (!/tests="1"/.test(xml) || !/failures="0"/.test(xml) || !/errors="0"/.test(xml)
      || !/skipped="0"/.test(xml) || !/<testcase\b[^>]*name="C01-E2"/.test(xml)) {
      throw new Error('Comparative XML did not pass the single requested probe');
    }
    const result = JSON.parse(readFileSync(resolve(target, 'C01-E2-result.json'), 'utf8'));
    const oracle = JSON.parse(readFileSync(resolve(target, 'C01-E2-oracle.json'), 'utf8')).at(-1);
    if (result.scope !== 'external guard T06-SOL-01' || result.executionOutcome !== 'SUCCESS'
      || result.actualStrategy !== 'SINGLE_AGENT' || JSON.stringify(oracle.broken) !== '[]'
      || JSON.stringify(oracle.vector) !== '[60]') throw new Error('Terminal or oracle mismatch');
    const snapshot = guard.snapshot();
    const resources = guard.resourceReport().current;
    const ids = Object.keys(resources.dispatches);
    const javaIds = JSON.parse(readFileSync(resolve(target, 'native-dispatch-ids.json'), 'utf8'));
    if (snapshot.campaign < 1 || snapshot.campaign !== snapshot.attempts['T06-SOL-01']
      || ids.length !== snapshot.campaign || JSON.stringify(ids) !== JSON.stringify(javaIds)
      || resources.campaign.inFlight.length || resources.campaign.usageUnknown.length
      || ids.some(id => !resources.dispatches[id].usage)) throw new Error('Dispatch or usage mismatch');
    guard.recordOutcome('T06-SOL-01', 'SUCCESS');
    verification = 'PASS';
  } catch (error) {
    appendFileSync(resolve(evidence, 'controller-error.log'), error.message + '\n');
    guard.stop('REHEARSAL_VERIFICATION_FAILURE');
  }
  writeFileSync(resolve(evidence, 'report.json'), JSON.stringify({ mode: 'OFFLINE_REHEARSAL',
    live: 'NOT RUN', verification, opened, processExitCode: code, counts: guard.snapshot(),
    resources: guard.resourceReport() }, null, 2) + '\n');
  proxy.closeAllConnections(); proxy.close(); bridge.closeAllConnections(); bridge.close();
  if (verification !== 'PASS') process.exitCode = 1;
}

run().catch(error => { console.error(error.message); process.exitCode = 1; });
