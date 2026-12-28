const assert = require('node:assert/strict');

function percentiles(samples) {
  assert.ok(samples.every(value => Number.isFinite(value) && value >= 0));
  if (!samples.length) return { n: 0, p50: null, p95: null, max: null };
  const sorted = [...samples].sort((a, b) => a - b);
  const interpolate = p => {
    const index = (sorted.length - 1) * p;
    const lower = Math.floor(index);
    return sorted[lower] + (index - lower) * (sorted[Math.ceil(index)] - sorted[lower]);
  };
  return { n: sorted.length, p50: interpolate(0.5), p95: interpolate(0.95), max: sorted.at(-1) };
}

function classify(row) {
  if (!row.clicked) return 'notRun';
  if (row.invalidDraft) return 'wrongDraft';
  if (row.validDraft && Number.isFinite(row.renderMs) && row.renderMs >= 0) {
    return row.renderMs <= 60_000 && !row.observedTimeout ? 'onTime' : 'late';
  }
  if (row.rejected || row.terminalWithoutDraft || row.observedTimeout) return 'noDraft';
  return 'missing';
}

function accountC12(rows) {
  const counts = { onTime: 0, late: 0, wrongDraft: 0, noDraft: 0, missing: 0, notRun: 0 };
  const deadline = { pass: 0, fail: 0, missing: 0 };
  let clicks = 0;
  let fallbackOnTime = 0;
  let observed60sViolations = 0;
  assert.equal(new Set(rows.map(row => row.id)).size, rows.length, 'one manifest row per click slot');
  for (const row of rows) {
    const outcome = classify(row);
    counts[outcome]++;
    if (outcome === 'notRun') continue;
    clicks++;
    if (outcome === 'onTime' && row.outcome === 'FALLBACK') fallbackOnTime++;
    if (outcome === 'late' || row.observedTimeout || row.renderMs > 60_000) observed60sViolations++;
    if (row.rejected) continue;
    deadline[row.deadline === 'PASS' ? 'pass' : row.deadline === 'FAIL' ? 'fail' : 'missing']++;
  }
  const violation = counts.late || counts.wrongDraft || counts.noDraft || deadline.fail || observed60sViolations;
  return {
    clicks, counts, shortfall: counts.notRun, fallbackOnTime, observed60sViolations, deadline,
    draftSuccess: { numerator: counts.onTime + counts.late, denominator: clicks },
    onTimeDraft: { numerator: counts.onTime, denominator: clicks },
    deadlineCompliance: { numerator: deadline.pass, denominator: deadline.pass + deadline.fail },
    status: violation ? 'FAIL'
      : clicks && counts.onTime === clicks && deadline.pass === clicks && !counts.notRun ? 'PASS' : 'NOT VERIFIED',
  };
}

function perf01Product(rows) {
  const result = accountC12(rows);
  const complete = rows.length === 12 && ['E0', 'E1', 'E2', 'E4'].every(
    strategy => rows.filter(row => row.strategy === strategy && row.budget === 'product').length === 3,
  );
  return { ...result, status: !complete && result.status === 'PASS' ? 'NOT VERIFIED' : result.status };
}

module.exports = { percentiles, accountC12, perf01Product };
