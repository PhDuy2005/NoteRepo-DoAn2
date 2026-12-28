const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const fs = require('node:fs');

const minute = 60_000;
const day = 1440 * minute;
const localDate = (time, zone) => new Intl.DateTimeFormat('sv-SE', { timeZone: zone }).format(time);
const dateAt = (date, delta) => new Date(Date.parse(date + 'T00:00Z') + delta * day).toISOString().slice(0, 10);

function currentWeek(zone) {
  const today = localDate(new Date(), zone);
  return dateAt(today, -((new Date(today).getUTCDay() + 6) % 7));
}

// Read the fixture constraints directly, with no calls into the scheduler or its validator.
function verifyDraft(draft, fixture, cutoffUpperBound, zone, local) {
  const rows = [...draft.sessions].sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
  const daily = {};
  let previousEnd = null;
  assert.equal(new Set(rows.map(row => row.logicalSessionId)).size, rows.length);
  for (const row of rows) {
    const start = Date.parse(row.startAt);
    const end = Date.parse(row.endAt);
    const date = localDate(start, zone);
    const toMinute = value => {
      const [hour, mins] = local(value).split(':').map(Number);
      return hour * 60 + mins;
    };
    const from = toMinute(row.startAt);
    const to = toMinute(row.endAt);
    const length = (end - start) / minute;
    assert.equal(row.taskId, fixture.taskId);
    assert.equal(row.source, 'RULE_BASED');
    assert.equal(row.pinned, false);
    assert.ok(start >= Date.parse(cutoffUpperBound) && end <= Date.parse(fixture.deadline));
    assert.ok(date >= fixture.week && date < dateAt(fixture.week, 7));
    assert.equal(localDate(end, zone), date);
    assert.ok(start % minute === 0 && end % minute === 0 && length >= 30 && length <= 180);
    assert.ok(from >= fixture.wake && to <= fixture.sleep);
    if (date === fixture.busy.localDate) {
      assert.ok(to <= fixture.busy.startMinute || from >= fixture.busy.endMinute);
    }
    if (previousEnd !== null) assert.ok(start - previousEnd >= 15 * minute);
    previousEnd = end;
    daily[date] = (daily[date] ?? 0) + length;
    assert.ok(daily[date] <= fixture.dailyCap);
  }
  const total = Object.values(daily).reduce((sum, value) => sum + value, 0);
  assert.equal(total, fixture.demand, 'fixture has capacity for all requested minutes');
  assert.deepEqual([draft.summary.demandMinutes, draft.summary.allocatedMinutes, draft.summary.shortfallMinutes],
    [fixture.demand, total, 0]);
  return { sessions: rows.length, total, daily, cutoffUpperBound, deadline: fixture.deadline,
    checks: ['task identity, unique session IDs and rule-based source', 'week, cutoff and deadline',
      'minute alignment and 30–180 minute duration', '15-minute gaps', 'sleep and busy exclusion',
      'daily cap and demand accounting'] };
}

async function demo(harness) {
  const { page, context, origin, zone, week, evidence, write, query, button, local, authorization,
    planner, begin, draftFor, revision, get, matchState, apply, modal, draftGrid, activeUi,
    picture, mutations, apiCapture, checkpoints, marker, setScenario } = harness;
  const report = {};
  const terminal = [];
  const fixture = { week, wake: 420, sleep: 1380, dailyCap: 180, demand: 195,
    deadline: dateAt(week, 6) + 'T15:00:00Z',
    busy: { title: 'Ca thư viện (mô phỏng)', kind: 'ONE_OFF', localDate: localDate(new Date(), zone),
      startMinute: 960, endMinute: 1020 } };
  const faultCalls = () => fs.readFileSync(evidence('provider.jsonl'), 'utf8').trim().split(/\r?\n/)
    .filter(Boolean).map(JSON.parse);
  const applyRequests = () => mutations.filter(event => event[2].endsWith('/apply')).length;
  const allocations = () => query(
    'SELECT JSON_ARRAY(id, revision_id, logical_session_id, task_id, start_at, end_at, source) FROM plan_session ORDER BY id');
  let stage = 'fixture';
  const title = 'Phác thảo bản đồ thư viện (mô phỏng)';

  function startStage(name) {
    stage = name;
    setScenario(name);
  }

  function pass() {
    report[stage] = 'PASS';
    console.log('PASS', stage);
  }

  async function seed(route, data, version) {
    const headers = { authorization: authorization(), 'Idempotency-Key': randomUUID() };
    if (version !== undefined) headers['If-Match'] = `"input-${version}"`;
    const response = await context.request.post(origin + '/api/v1' + route, { data, headers });
    const payload = await response.json();
    const nextVersion = response.headers()['x-input-version'];
    apiCapture.push({ scenario: stage, source: 'fixture API', route, method: 'POST',
      status: response.status(), inputVersion: nextVersion, data: payload.data, errorCode: payload.error?.code });
    assert.ok(response.ok(), `POST ${route}: ${response.status()} ${payload.error?.code ?? ''}`);
    return { data: payload.data, version: Number(nextVersion) };
  }

  async function observeRun(receipt, expected, callCount) {
    assert.ok(Number.isSafeInteger(receipt.runId));
    const api = await get('/planning-runs/' + receipt.runId);
    const [db] = query(`SELECT JSON_OBJECT('status',status,'errorCode',error_code,'revisionId',revision_id,
      'requestedStrategy',JSON_EXTRACT(policy_json,'$.strategy'),'rulesVersion',JSON_EXTRACT(policy_json,'$.rulesVersion'),
      'acceptedAt',JSON_EXTRACT(policy_json,'$.acceptedAt'),'terminal',terminal_json)
      FROM planning_run WHERE id=${receipt.runId}`);
    const calls = faultCalls();
    terminal.push({ stage, receipt, api, db, providerResponse: calls.at(-1) });
    write('terminal.json', terminal);
    assert.deepEqual([api.status, api.errorCode ?? null, api.revisionId ?? null], expected);
    assert.deepEqual([db.status, db.errorCode, db.revisionId], expected);
    assert.deepEqual([db.requestedStrategy, db.rulesVersion], ['WORKFLOW', 'W5-1']);
    assert.deepEqual([db.terminal.actualStrategy, db.terminal.verifiedCandidates], ['DETERMINISTIC', 0]);
    assert.equal(db.terminal.generationAttempts, 1);
    assert.equal(calls.length, callCount);
    assert.equal(calls.at(-1).status, 429);
    return db;
  }

  try {
    startStage('fixture');
    const authenticated = page.waitForRequest(request =>
      new URL(request.url()).pathname.startsWith('/api/v1/') && Boolean(request.headers().authorization));
    await Promise.all([authenticated, page.goto(origin + '/profile')]);
    const profile = await seed('/profile', { fullName: 'Trần An Nhiên (mô phỏng)', timezone: zone,
      targetSessionMinutes: 60, maxDailyMinutes: fixture.dailyCap, preferredPeriod: 'MORNING',
      sleepStartMinute: fixture.sleep, wakeMinute: fixture.wake });
    await seed('/availability/blocks', fixture.busy, profile.data.inputVersion);
    const course = await seed('/courses', { name: 'Thiết kế thông tin (mô phỏng)', code: 'T08', color: '#2563EB' });
    const task = await seed('/tasks', { title, courseId: course.data.id, importance: 4, type: 'PROJECT',
      estimatedMinutes: fixture.demand, deadlineAt: fixture.deadline }, course.version);
    fixture.taskId = task.data.id;
    write('fixture.json', fixture);
    pass();

    startStage('valid fallback');
    await planner();
    const before = await matchState('before-generate');
    assert.equal(before.activeRevisionId, null);
    assert.equal(before.draftRevisionId, null);
    assert.equal(faultCalls().length, 0);
    const run = await begin('GENERATE');
    const draft = await draftFor(run, '01-fallback-draft');
    const published = await observeRun(run, ['SUCCEEDED', null, draft.revisionId], 1);
    assert.deepEqual([published.terminal.outcome, published.terminal.termination, published.terminal.provenance],
      ['FALLBACK', 'PROVIDER_FAILED', 'RULE_BASED']);
    assert.deepEqual([draft.rulesVersion, draft.summary.provenance, draft.summary.executionOutcome,
      draft.summary.fallbackReason], ['W5-1', 'RULE_BASED', 'FALLBACK', 'PROVIDER_FAILED']);
    // The snapshot was captured before the provider received the request.
    marker(stage, verifyDraft(draft, fixture, faultCalls()[0].at, zone, local));
    const warning = draftGrid.locator('.sf-banner--warning').filter({ hasText: 'Đề xuất dùng phương án dự phòng' });
    await warning.getByText('Bản nháp được tạo bằng quy tắc lập lịch do không có kết quả AI hợp lệ. Hãy xem kỹ các phiên trước khi quyết định.').waitFor();
    await warning.screenshot({ path: evidence('02-fallback-warning.png') });
    assert.equal(await activeUi.count(), 0);
    assert.equal((await matchState('fallback-ready')).activeRevisionId, null);
    assert.equal(applyRequests(), 0);
    pass();

    startStage('explicit Apply and reload');
    await apply(draft, null, '03-applied');
    assert.equal(applyRequests(), 1);
    const activeBeforeReload = await revision(draft.planId, draft.revisionId);
    await page.reload();
    await activeUi.getByText(title, { exact: true }).first().waitFor();
    const reloaded = await matchState('04-reload');
    assert.deepEqual([reloaded.activeRevisionId, reloaded.draftRevisionId], [draft.revisionId, null]);
    assert.deepEqual(await revision(draft.planId, draft.revisionId), activeBeforeReload);
    assert.equal(await activeUi.locator('.sf-session-card').count(), draft.sessions.length);
    const times = await activeUi.locator('.sf-session-card__time').allTextContents();
    const rendered = times.map(text => text.match(/\d\d:\d\d\s*–\s*\d\d:\d\d/)?.[0].replace(/\s/g, ''));
    assert.deepEqual(rendered.sort(), draft.sessions.map(row => local(row.startAt) + '–' + local(row.endAt)).sort());
    await picture('04-reload');
    pass();

    startStage('invalid fallback');
    const currentProfile = await get('/profile');
    await seed('/tasks', { title: 'Hoàn thiện bản đồ (mô phỏng)', courseId: course.data.id,
      importance: 3, type: 'PROJECT', estimatedMinutes: 60, deadlineAt: fixture.deadline }, currentProfile.inputVersion);
    // Extra demand keeps the real REPLAN on the provider path instead of a zero-demand preflight exit.
    await planner();
    const beforeInvalid = await matchState('before-invalid');
    const beforeRows = allocations();
    const invalidMarker = process.env.W11_INVALID_FALLBACK;
    fs.writeFileSync(invalidMarker, 'T08 only', { flag: 'wx' });
    try {
      const invalid = await begin('REPLAN');
      await modal.getByText('Không tìm được phương án hợp lệ. Hãy kiểm tra dữ liệu học tập và thời gian rảnh.',
        { exact: true }).waitFor({ timeout: 65_000 });
      await picture('05-invalid-fallback');
      assert.equal(await button('Xem bản nháp', modal).count(), 0);
      const failed = await observeRun(invalid, ['FAILED', 'PLAN_INVALID', null], 2);
      assert.deepEqual([failed.terminal.outcome, failed.terminal.termination], ['FAILED', 'PLAN_INVALID']);
    } finally {
      fs.rmSync(invalidMarker, { force: true });
    }
    const invalidEngine = JSON.parse(fs.readFileSync(evidence('invalid-engine.json'), 'utf8'));
    assert.deepEqual([invalidEngine.valid, invalidEngine.allocations], [false, 0]);
    assert.ok(invalidEngine.violations.some(row => row.code === 'DAY_OR_WEEK'));
    assert.ok(invalidEngine.violations.some(row => row.code === 'DURATION_OR_ALIGNMENT'));
    await button('Đóng', modal).click();
    await page.reload();
    await activeUi.waitFor();
    const afterInvalid = await matchState('after-invalid-reload');
    assert.deepEqual([afterInvalid.planId, afterInvalid.activeRevisionId, afterInvalid.draftRevisionId],
      [beforeInvalid.planId, beforeInvalid.activeRevisionId, beforeInvalid.draftRevisionId]);
    assert.deepEqual(checkpoints['after-invalid-reload'].db, checkpoints['before-invalid'].db);
    const afterRows = allocations();
    assert.deepEqual(afterRows, beforeRows);
    assert.equal(await draftGrid.count(), 0);
    assert.equal(applyRequests(), 1);
    checkpoints['before-invalid'].allSessions = beforeRows;
    checkpoints['after-invalid-reload'].allSessions = afterRows;
    marker(stage, { violations: invalidEngine.violations.map(row => row.code), noNewRevision: true,
      noNewAllocation: true, activeRevisionId: afterInvalid.activeRevisionId, draftRevisionId: null });
    await picture('06-after-invalid-reload');
    pass();
  } catch (error) {
    report[stage] = 'FAIL';
    throw error;
  } finally {
    const stages = ['fixture', 'valid fallback', 'explicit Apply and reload', 'invalid fallback'];
    write('report.json', Object.fromEntries(stages.map(name => [name, report[name] ?? 'NOT RUN'])));
  }
}

module.exports = { currentWeek, demo };
