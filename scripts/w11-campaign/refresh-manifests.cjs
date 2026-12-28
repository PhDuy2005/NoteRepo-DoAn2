'use strict';

// Refresh only offline source snapshots. The Sol baseline and all live state remain unchanged.
const { readFileSync, writeFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { prepareManifest, serializedManifest } = require('./manifest.cjs');

const root = resolve(__dirname, '../..');
const folder = resolve(root, 'document/agent-report/dev-note/W11-e2e-evaluation/l02-c');
const runtimePath = resolve(folder, 'runtime-manifest.json');
const solPath = resolve(folder, 'sol-t06-runtime-lock.json');
const mode = process.argv[2];
if (!['--check', '--write'].includes(mode)) throw new Error('Expected --check or --write');
const normalize = s => s.replaceAll('\r\n', '\n');
const before = normalize(readFileSync(solPath, 'utf8'));
const lock = JSON.parse(before);
if (lock.executionReady !== false || lock.liveAuthorized !== false
    || lock.binding.liveEgressIsolation !== 'NOT VERIFIED'
    || lock.attempts.some(row => row.status !== 'NOT RUN')) {
  throw new Error('Refusing to refresh a Sol lock with changed live state');
}
const prepared = prepareManifest();
const runtime = serializedManifest(prepared);
// Keep historical sourceSha256Lf and runtimeRevision intact. Insert or replace only the
// separately labelled uncommitted working-tree snapshot; never rewrite attempt records.
let sol = before.replace(/^  "workingTreeSnapshotStatus": .*,\n/m, '')
  .replace(/^  "workingTreeSourceSha256Lf": \{[\s\S]*?^  \},\n/m, '');
const hashes = JSON.stringify(prepared.sourceSha256Lf, null, 2).split('\n')
  .map((line, index) => index ? '  ' + line : line).join('\n');
const marker = '  "executionReady": false,\n';
if (sol.split(marker).length !== 2) throw new Error('Sol lock marker is not unique');
sol = sol.replace(marker, '  "workingTreeSnapshotStatus": "UNCOMMITTED_WORKING_TREE",\n'
  + '  "workingTreeSourceSha256Lf": ' + hashes + ',\n' + marker);
JSON.parse(sol);
if (mode === '--check') {
  if (normalize(readFileSync(runtimePath, 'utf8')) !== runtime || before !== sol) {
    throw new Error('Offline source snapshot is stale');
  }
  console.log('PASS offline LF source snapshots match working tree');
} else {
  writeFileSync(runtimePath, runtime, 'utf8');
  writeFileSync(solPath, sol, 'utf8');
  console.log('Refreshed offline LF source snapshots; historical revision and live state preserved');
}
