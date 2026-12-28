const assert = require('node:assert/strict');
const { createHash } = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { accountC12, perf01Product, percentiles } = require('./w11-nfr-metrics.cjs');

const [source, destination] = process.argv.slice(2);
const read = (file) => JSON.parse(fs.readFileSync(path.join(source, file), 'utf8').replace(/^\uFEFF/, ''));
const optional = (file) => fs.existsSync(path.join(source, file)) ? read(file) : null;
const sum = (rows, pick) => rows.reduce((total, row) => total + pick(row), 0);
const rate = (numerator, denominator) => ({ numerator, denominator });
const applicableRate = (numerator, denominator) => denominator ? rate(numerator, denominator) : 'N/A';
const unverified = { status: 'NOT VERIFIED', value: 'UNAVAILABLE' };
const stable = (value) => JSON.stringify(value);
const manifest = read('comparative-manifest.json');
const original = JSON.parse(fs.readFileSync(path.join(__dirname, '../../document/agent-report/dev-note',
  'W11-e2e-evaluation/t06-t07/comparative-manifest.json'), 'utf8'));
assert.deepEqual(manifest, original);
assert.equal(manifest.cells.filter(cell => cell.requestedBudget === 'matched' && cell.status === 'NOT RUN').length, 120);

function ledgerRow(cell) {
  const { id } = cell;
  const metrics = optional(id + '-metrics.json');
  const result = optional(id + '-result.json');
  const trace = metrics?.trace;
  const capture = optional(id + '-captured.json');
  const browser = optional(id + '-browser.json');
  const overlap = optional(id + '-overlap.json');
  const policy = optional(id + '-policy.json');
  const snapshot = optional(id + '-snapshot.json');
  // The oracle checks real protected IDs per run. Normalize those IDs only for cross-owner pairing.
  if (snapshot) snapshot[8] = snapshot[8].map(({ id: logicalId, ...row }) => row);
  const snapshotShape = snapshot && createHash('sha256').update(stable(snapshot)).digest('hex');
  const participation = result ? 'PASS' : capture || browser?.clicked ? 'FAIL' : 'NOT RUN';
  const terminal = result?.terminal ?? null;
  const persisted = metrics?.persisted ?? null;
  const deadline = persisted && terminal.queueMillis + terminal.computeMillis < 55_000
    && persisted.elapsedMs < 60_000 && persisted.acceptedToWorkerReturnMs < 60_000 && persisted.limitMs === 60_000 ? 'PASS' : 'NOT VERIFIED';
  return {
    ...cell, status: participation, snapshotShape, policyHash: capture?.policyHash, terminal,
    runId: result?.runId ?? capture?.runId ?? browser?.runId,
    revisionId: result?.draftRevisionId, quality: metrics?.quality, oracle: metrics?.oracle,
    protectedExpected: metrics?.protectedExpected, protectedPreserved: metrics?.protectedPreserved,
    usage: metrics?.trace && { modelHttpCalls: metrics.trace.httpCalls, inputTokens: metrics.trace.inputTokens,
      outputTokens: metrics.trace.outputTokens, responsesWithUsage: metrics.trace.usageResponses },
    policy,
    reliability: metrics?.reliability && { ...metrics.reliability, countedBudgetViolation: countedBudgetViolation(policy, terminal) },
    // Legacy Multi-Agent metrics contained a scripted verdict without a recorded validation result.
    firstCandidate: trace && (trace.firstCandidateFromTrace
      ?? (cell.requestedStrategy === 'MULTI_AGENT' ? 'UNAVAILABLE' : trace.firstCandidate ?? 'UNAVAILABLE')),
    invalidToolArguments: metrics?.trace?.invalidToolArguments,
    deadline,
    acceptedToWorkerReturnMs: persisted?.acceptedToWorkerReturnMs,
    receiptTrace: metrics?.trace?.verdict,
    overlapNs: overlap?.overlapNs,
    peakConcurrentChildTransports: childTransportPeak(overlap, result),
    pairedBatches: overlap?.pairedBatches,
    latency: persisted && { queueMs: persisted.queueMs, computeMs: terminal.computeMillis,
      elapsedMs: persisted.elapsedMs, postComputeMs: persisted.elapsedMs - persisted.queueMs - terminal.computeMillis },
    browser: browser && { ...browser, strategy: cell.configuration, budget: cell.requestedBudget, deadline,
      validDraft: Boolean(metrics && result && browser.uiMatchesApi && !metrics.oracle.broken.length),
      outcome: terminal?.outcome },
  };
}

function childTransportPeak(overlap, result) {
  if (!overlap || !result || overlap.runId !== result.runId || !Array.isArray(overlap.spans)
      || overlap.spans.length !== result.scriptCalls) return undefined;
  const spans = overlap.spans.filter(span => ['planner', 'critic'].includes(span.role));
  if (!spans.length || spans.some(({ startNs, endNs }) =>
    !Number.isSafeInteger(startNs) || !Number.isSafeInteger(endNs) || endNs <= startNs)) return undefined;
  // Half-open transport spans. End events precede starts at the same clock tick.
  const edges = spans.flatMap(({ startNs, endNs }) => [[startNs, 1], [endNs, -1]])
    .sort(([timeA, deltaA], [timeB, deltaB]) => timeA - timeB || deltaA - deltaB);
  let active = 0;
  let peak = 0;
  for (const [, delta] of edges) {
    active += delta;
    peak = Math.max(peak, active);
  }
  return peak;
}

function countedBudgetViolation(policy, terminal) {
  const proposals = 1 + Math.min(policy.repairCap, 3);
  const agent = policy.agentPolicy;
  const multi = policy.multiAgentPolicy;
  const limits = {
    DETERMINISTIC: [0, 0, 0, 0],
    WORKFLOW: [proposals, 0, 0, proposals],
    SINGLE_AGENT: [agent?.maxSteps, agent?.maxSteps, 0, proposals],
    MULTI_AGENT: [multi?.maxModelCalls, multi?.maxToolCalls, multi?.maxDelegations, proposals],
  }[policy.strategy];
  assert.ok(limits.every(Number.isFinite));
  const counters = [terminal.modelCalls, terminal.toolCalls, terminal.delegations, terminal.generationAttempts];
  assert.ok(counters.every(Number.isSafeInteger));
  return counters.some((count, index) => count > limits[index]);
}

const rows = manifest.cells.filter(cell => cell.requestedBudget === 'product').map(ledgerRow);
assert.equal(rows.length, 120);
assert.equal(new Set(rows.map(row => row.id)).size, rows.length);
assert.deepEqual([...new Set(rows.map(row => row.fixture))], ['C01', 'C02', 'C03', 'C04', 'C05', 'C06', 'C12', 'Replan25']);
const completed = rows.filter(row => row.status === 'PASS');
assert.equal(new Set(completed.map(row => row.runId)).size, completed.length);
assert.equal(new Set(completed.map(row => row.revisionId)).size, completed.length);
const configurations = ['E0', 'E1', 'E2', 'E3', 'E4'];
const c12 = rows.filter(row => row.fixture === 'C12').map(row => row.browser
  ?? { id: row.id, clicked: false, strategy: row.configuration, budget: 'product' });
function c12Report(cohort, summarize) {
  const { deadlineCompliance, ...result } = summarize(cohort);
  return { ...result, harnessDeadlineChecks: deadlineCompliance,
    renderMs: percentiles(cohort.filter(row => row.validDraft && row.renderMs >= 0)
    .map(row => row.renderMs)) };
}

function strategyStats(configuration) {
  const slots = rows.filter(row => row.configuration === configuration);
  const observed = slots.filter(row => row.status === 'PASS');
  const comparable = configuration !== 'E0';
  const multi = ['E3', 'E4'].includes(configuration);
  const busy = observed.filter(row => Number.isFinite(row.quality.preferredMutableMinutes));
  const allocated = sum(observed, row => row.quality.allocatedMinutes);
  const mutable = sum(observed, row => row.quality.mutableMinutes);
  const tokensIn = sum(observed, row => row.usage.inputTokens);
  const tokensOut = sum(observed, row => row.usage.outputTokens);
  const receivedUsage = observed.filter(row => row.usage.modelHttpCalls === row.usage.responsesWithUsage);
  const fullPath = observed.filter(row => row.receiptTrace === 'PASS' && !row.oracle.broken.length
    && row.terminal.outcome === 'SUCCESS' && row.requestedStrategy === row.terminal.actualStrategy);
  const transportPeaks = observed.map(row => row.peakConcurrentChildTransports);
  const firstCandidateMissing = observed.filter(row => row.firstCandidate === 'UNAVAILABLE').length;
  const invalidInitial = observed.filter(row => row.firstCandidate === 'INVALID').length;
  const peakConcurrentChildTransports = transportPeaks.length && transportPeaks.every(Number.isFinite)
    ? Math.max(...transportPeaks) : 'UNAVAILABLE';
  return {
    planned: slots.length, completed: observed.length,
    M1: {
      validDraft: rate(observed.filter(row => !row.oracle.broken.length).length, observed.length),
      invalidPublication: rate(observed.filter(row => row.oracle.broken.length).length, slots.length),
      protected: rate(sum(observed, row => row.protectedPreserved), sum(observed, row => row.protectedExpected)),
      firstCandidate: comparable ? rate(observed.filter(row => row.firstCandidate === 'VALID').length,
        observed.filter(row => row.firstCandidate === 'VALID' || row.firstCandidate === 'INVALID').length) : 'N/A',
      missingFirstCandidate: comparable ? firstCandidateMissing : 'N/A',
      firstCandidateVerification: !comparable ? 'N/A' : firstCandidateMissing ? 'NOT VERIFIED' : 'PASS',
      repairSuccess: comparable && (firstCandidateMissing || invalidInitial || !observed.length) ? unverified : 'N/A',
      unauthorizedAccessCount: unverified,
      latePublicationCount: unverified,
      invalidToolArguments: sum(observed, row => row.invalidToolArguments),
    },
    M2: {
      demandCoverage: rate(allocated, sum(observed, row => row.quality.demandMinutes)),
      fullAiPathDemandCoverage: comparable
        ? applicableRate(sum(fullPath, row => row.quality.allocatedMinutes), sum(fullPath, row => row.quality.demandMinutes))
        : 'N/A',
      unmetMinutes: sum(observed, row => row.quality.unmetMinutes),
      priorityEqualToW5: rate(observed.filter(row => stable(row.quality.priorityVector)
        === stable(row.quality.baselineVector)).length, observed.length),
      preferredPeriodMatch: applicableRate(sum(busy, row => row.quality.preferredMutableMinutes),
        sum(busy, row => row.quality.mutableMinutes)),
      mutableSessions: sum(observed, row => row.quality.sessionCount),
      freeCapacityMinutes: sum(observed, row => row.quality.freeCapacityMinutes),
      meanSessionDuration: applicableRate(mutable, sum(observed, row => row.quality.sessionCount)),
      meanSessionsPerTask: applicableRate(sum(observed, row => row.quality.sessionCount),
        sum(observed, row => Object.keys(row.quality.mutableSessionsByTask).length)),
    },
    M3: {
      fullScriptedPath: rate(fullPath.length, slots.length),
      outcomes: Object.fromEntries(['SUCCESS', 'PARTIAL', 'FALLBACK', 'FAILED', 'STALE']
        .map(outcome => [outcome, rate(observed.filter(row => row.terminal.outcome === outcome).length, slots.length)])),
      repairs: sum(observed, row => row.terminal.repairs),
      modelCallsGranted: sum(observed, row => row.terminal.modelCalls),
      modelHttpCalls: sum(observed, row => row.usage.modelHttpCalls),
      tools: sum(observed, row => row.terminal.toolCalls),
      delegations: multi ? sum(observed, row => row.terminal.delegations) : 'N/A',
      criticUtilization: multi ? rate(observed.filter(row => row.pairedBatches === 1).length, observed.length) : 'N/A',
      feedbackRepairRate: multi ? unverified : 'N/A',
      partialRescue: comparable ? 'NOT RUN' : 'N/A',
      parallel: multi ? rate(observed.filter(row => row.overlapNs > 0).length, observed.length) : 'N/A',
    },
    M4: {
      ...Object.fromEntries(['queueMs', 'computeMs', 'elapsedMs', 'postComputeMs']
        .map(key => [key, percentiles(observed.map(row => row.latency[key]))])),
      finalizationMs: 'UNAVAILABLE',
      timeToTerminalWithoutDraftMs: 'N/A',
      deadlineCompliance: unverified,
      harnessDeadlineChecks: rate(observed.filter(row => row.deadline === 'PASS').length, observed.length),
      parallelOverlapNs: multi ? percentiles(observed.map(row => row.overlapNs)) : 'N/A',
    },
    M5: { tokensIn, tokensOut, totalTokens: tokensIn + tokensOut,
      usageResponses: rate(sum(observed, row => row.usage.responsesWithUsage),
        sum(observed, row => row.usage.modelHttpCalls)),
      runsMissingUsage: observed.length - receivedUsage.length,
      // This fixture cohort has complete usage and consists exclusively of full scripted paths.
      tokenEfficiency: !comparable ? 'N/A'
        : receivedUsage.length !== observed.length || fullPath.length !== observed.length ? 'UNAVAILABLE'
          : applicableRate(1000 * mutable, tokensIn + tokensOut),
      peakConcurrentSubagents: multi ? unverified : 'N/A',
      peakConcurrentChildTransports: multi ? peakConcurrentChildTransports : 'N/A',
      estimatedProviderCost: 'N/A' },
    M6: {
      receiptTraceConsistency: rate(observed.filter(row => row.receiptTrace === 'PASS').length, slots.length),
      deniedCrossOwnerReads: sum(observed, row => row.reliability.deniedCrossOwnerReads),
      duplicateActive: sum(observed, row => row.reliability.duplicateActive),
      budgetViolationCount: unverified,
      countedBudgetViolations: observed.filter(row => row.reliability.countedBudgetViolation).length,
      stalePublications: sum(observed, row => row.reliability.stalePublications),
      unauthorizedAccessCount: unverified,
      lateCandidateAcceptanceCount: unverified,
      sensitiveDataLeakageCount: 'NOT RUN',
      timeoutRecovery: 'NOT RUN',
      transportCancellation: comparable ? { client: 'NOT RUN', provider: 'NOT RUN' } : 'N/A',
    },
  };
}

const pairs = rows.filter(row => row.configuration !== 'E0').flatMap(row => {
  const comparators = row.configuration === 'E4' ? ['E0', 'E3'] : ['E0'];
  return comparators.map(configuration => {
    const baseline = rows.find(other => other.fixture === row.fixture && other.repetition === row.repetition
      && other.configuration === configuration);
    const paired = row.status === 'PASS' && baseline.status === 'PASS' && row.snapshotShape === baseline.snapshotShape;
    return { id: row.id, baseline: baseline.id, status: paired ? 'PASS' : 'NOT VERIFIED',
      deltaMs: paired ? row.latency.elapsedMs - baseline.latency.elapsedMs : null,
      deltaAllocatedMinutes: paired ? row.quality.allocatedMinutes - baseline.quality.allocatedMinutes : null };
  });
});
const summary = {
  metricSpec: 'W6.5 M1–M6 v1', scope: 'Product offline / scripted W5 allocations and token receipts',
  planned: rows.length, completed: completed.length, distinctWorkloads: new Set(rows.map(row => row.fixture)).size,
  matchedNotRun: 120, matched: 'NOT VERIFIED', live: 'NOT RUN',
  evidence: {
    feedbackRepairRate: 'Planner repair telemetry does not record delivery of validated Critic feedback.',
    latePublicationCount: 'Persisted elapsed time and worker return bound are available, but transaction fence checks were not captured.',
    lateCandidateAcceptanceCount: 'Compute duration is available, but timed candidate acceptance at the cutoff was not captured.',
    peakConcurrentSubagents: 'Child starts and HTTP spans are available, but child invocation finish events were not captured.',
    sensitiveDataLeakageCount: 'Full payload, log, trace and artifact marker checks were not run in Product.',
  },
  byConfiguration: Object.fromEntries(configurations.map(config => [config, strategyStats(config)])),
  paired: rate(pairs.filter(pair => pair.status === 'PASS').length, pairs.length),
  browser: {
    productNfr: c12Report(c12.filter(row => row.strategy !== 'E3'), perf01Product),
    experimentalE3: c12Report(c12.filter(row => row.strategy === 'E3'), accountC12),
    experimentalMatchedNotRun: 15,
  },
};
fs.mkdirSync(destination, { recursive: true });
const write = (name, contents) => fs.writeFileSync(path.join(destination, name), contents, { flag: 'wx' });
write('run-ledger.jsonl', rows.map(stable).join('\n') + '\n');
write('paired-deltas.jsonl', pairs.map(stable).join('\n') + '\n');
write('summary.json', JSON.stringify(summary, null, 2) + '\n');
assert.equal(completed.length, 120, 'All 120 product rows must have execution evidence');
assert.ok(completed.every(row => !row.reliability.countedBudgetViolation && row.deadline === 'PASS'));
assert.equal(summary.byConfiguration.E3.M3.parallel.numerator, 0);
assert.equal(summary.byConfiguration.E4.M3.parallel.numerator, 24);
assert.equal(summary.paired.numerator, pairs.length, 'Snapshot pairing');
assert.equal(summary.browser.productNfr.status, 'PASS');
assert.equal(summary.browser.experimentalE3.status, 'PASS');
