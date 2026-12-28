const assert = require('node:assert/strict');
const { test } = require('node:test');
const { percentiles, accountC12, perf01Product } = require('./w11-nfr-metrics.cjs');

test('M4 v1 uses unrounded linear interpolation', () => {
  const samples = [40, 10, 30, 20];
  assert.deepEqual(percentiles(samples), { n: 4, p50: 25, p95: 38.5, max: 40 });
  assert.deepEqual(samples, [40, 10, 30, 20]);
  assert.deepEqual(percentiles([]), { n: 0, p50: null, p95: null, max: null });
  assert.deepEqual(percentiles([17]), { n: 1, p50: 17, p95: 17, max: 17 });
  assert.deepEqual(percentiles([4, 4, 4]), { n: 3, p50: 4, p95: 4, max: 4 });
});

const onTime = { clicked: true, validDraft: true, renderMs: 1000, deadline: 'PASS' };
const manifest = (...rows) => rows.map((row, id) => ({ ...row, id }));

test('C12 preserves all six clicks and a separate unclicked shortfall', () => {
  const rows = manifest(onTime,
    { ...onTime, renderMs: 60_000, outcome: 'FALLBACK' },
    { ...onTime, renderMs: 60_001 },
    { clicked: true, invalidDraft: true, deadline: 'PASS' },
    { clicked: true, rejected: true },
    { clicked: true });
  const expect = result => {
    assert.equal(result.status, 'FAIL');
    assert.equal(result.clicks, 6);
    assert.equal(result.fallbackOnTime, 1);
    assert.equal(result.observed60sViolations, 1);
    assert.deepEqual(result.draftSuccess, { numerator: 3, denominator: 6 });
    assert.deepEqual(result.onTimeDraft, { numerator: 2, denominator: 6 });
    assert.deepEqual(result.deadlineCompliance, { numerator: 4, denominator: 4 });
    assert.deepEqual(result.deadline, { pass: 4, fail: 0, missing: 1 });
  };
  expect(accountC12(rows));
  const withUnclicked = accountC12([...rows, { id: 6, clicked: false }]);
  expect(withUnclicked);
  assert.equal(withUnclicked.shortfall, 1);
  assert.deepEqual(withUnclicked.counts, { onTime: 2, late: 1, wrongDraft: 1, noDraft: 1, missing: 1, notRun: 1 });
});

test('terminal without draft, pre-admission rejection and observed timeout fail', () => {
  for (const reason of ['terminalWithoutDraft', 'rejected', 'observedTimeout']) {
    const result = accountC12(manifest({ clicked: true, [reason]: true }));
    assert.equal(result.status, 'FAIL');
    assert.equal(result.counts.noDraft, 1);
    assert.equal(result.deadline.missing, Number(reason !== 'rejected'));
  }
  const late = accountC12(manifest({ ...onTime, observedTimeout: true, renderMs: 61_200 }));
  assert.equal(late.status, 'FAIL');
  assert.equal(late.observed60sViolations, 1);
  assert.equal(late.counts.late, 1);
  assert.equal(late.counts.noDraft, 0);
  assert.equal(late.clicks, 1);
});

test('missing timestamps and empty sample stay NOT VERIFIED, deadline violations fail', () => {
  assert.equal(accountC12([]).status, 'NOT VERIFIED');
  assert.equal(accountC12(manifest(onTime, { ...onTime, renderMs: null })).status, 'NOT VERIFIED');
  assert.equal(accountC12(manifest({ ...onTime, deadline: undefined })).status, 'NOT VERIFIED');
  const failingDeadline = accountC12(manifest({ ...onTime, deadline: 'FAIL' }));
  assert.equal(failingDeadline.status, 'FAIL');
  assert.deepEqual(failingDeadline.deadlineCompliance, { numerator: 0, denominator: 1 });
});

test('C12 keeps a negative render duration in the click denominator without crediting success', () => {
  const result = accountC12(manifest(onTime, { ...onTime, renderMs: -1, outcome: 'FALLBACK' }));
  assert.equal(result.status, 'NOT VERIFIED');
  assert.equal(result.counts.missing, 1);
  assert.equal(result.fallbackOnTime, 0);
  assert.equal(result.observed60sViolations, 0);
  assert.deepEqual(result.draftSuccess, { numerator: 1, denominator: 2 });
  assert.deepEqual(result.onTimeDraft, { numerator: 1, denominator: 2 });
});

test('product gate requires the exact approved allocation and retains observed violations', () => {
  const rows = manifest(...['E0', 'E1', 'E2', 'E4'].flatMap(strategy =>
    Array.from({ length: 3 }, () => ({ ...onTime, strategy, budget: 'product' }))));
  assert.equal(perf01Product(rows).status, 'PASS');
  assert.equal(perf01Product(rows.slice(1)).status, 'NOT VERIFIED');
  assert.equal(perf01Product([...rows.slice(1), { ...rows[0], strategy: 'E3' }]).status, 'NOT VERIFIED');
  assert.equal(perf01Product([{ ...rows[0], renderMs: 60_001 }]).status, 'FAIL');
  assert.throws(() => accountC12([rows[0], rows[0]]), /one manifest row/);
});
