const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const fs = require('node:fs');
const { percentiles, perf01Product } = require('./w11-nfr-metrics.cjs');

const draftGrid = '.sf-planner__review-grid';
const notice = '.sf-calendar-page p[role="status"]';
const generateCohorts = ['cold', 'warm-up', 'instrumentation'];
const checkInCohorts = ['cold', 'cold', 'warm-up', 'warm-up', ...Array(10).fill('measured')];
const productSlots = ['E0', 'E1', 'E2', 'E4'].flatMap(strategy =>
  [1, 2, 3].map(index => ({ id: `${strategy}-${index}`, strategy, budget: 'product', clicked: false })));

// Arm the probe on the actual input event, before Vue handles the click.
// Keep timestamps in this document's monotonic clock, including during the fixed fixture date.
async function arm(target, kind) {
  await target.evaluate((button, { kind, draftGrid, notice }) => {
    const probe = { frames: [] };
    window.w11Timing = probe;
    const visible = element => element?.getClientRects().length && getComputedStyle(element).visibility === 'visible';
    button.addEventListener('click', event => {
      if (!event.isTrusted) return;
      probe.clickAt = event.timeStamp;
      let previous = '';
      function observe() {
        if (probe.done || window.w11Timing !== probe) return;
        const now = performance.now();
        if (kind === 'check-in') {
          const status = [...document.querySelectorAll(notice)].find(element =>
            visible(element) && element.textContent.trim().startsWith('Đã ghi nhận '));
          if (status) {
            probe.frames.push({ at: now, text: status.textContent.trim() });
            return;
          }
        } else {
          const grid = document.querySelector(draftGrid);
          const revisionId = grid?.dataset.revisionId;
          const covered = Boolean(document.querySelector('.run-progress[role="dialog"], .run-progress [role="dialog"]'));
          const key = revisionId && visible(grid) ? revisionId + ':' + covered : '';
          if (key && key !== previous) {
            const cards = [...grid.querySelectorAll('.sf-session-card')].map(card => ({
              title: card.querySelector('.sf-session-card__title').textContent.trim(),
              time: card.querySelector('.sf-session-card__time').textContent.trim(),
            }));
            probe.frames.push({ at: now, revisionId: Number(revisionId), covered, cards });
          }
          previous = key;
        }
        if (now - probe.clickAt < 70_000) requestAnimationFrame(observe);
      }
      requestAnimationFrame(observe);
    }, { once: true, capture: true });
  }, { kind, draftGrid, notice });
}

const finish = page => page.evaluate(() => {
  if (!window.w11Timing) return null;
  window.w11Timing.done = true;
  return window.w11Timing;
});

async function experiment(row, page, run) {
  try {
    await run();
  } catch (error) {
    row.error = error.message.split('\n')[0];
    row.probe ??= await finish(page).catch(() => null);
  }
}

async function measure({ page, context, origin, week, query, button, write, picture, local, authorization }) {
  const generate = generateCohorts.map((cohort, index) => ({ id: index + 1, cohort }));
  const checkIns = checkInCohorts.map((cohort, index) => ({
    id: index + 1, cohort, outcome: index % 2 === 0 ? 'COMPLETED' : 'PARTIALLY_COMPLETED',
  }));
  const fixture = { courseCount: 10, taskCount: 25, minutesPerTask: 60, dailyCap: 180,
    deadline: '2027-01-03T15:00:00Z', week };
  write('manifest.json', { fixture, generate, checkIns, observationMs: 70_000, provider: 'disabled',
    productSlots, experimentalC12: { required: 18, collected: 0 } });

  async function api(route, method = 'GET', data, version) {
    assert.ok(authorization(), 'synthetic login required');
    const headers = { authorization: authorization() };
    if (method !== 'GET') headers['Idempotency-Key'] = randomUUID();
    if (version !== undefined) headers['If-Match'] = `"input-${version}"`;
    const response = await context.request.fetch(origin + '/api/v1' + route, { method, data, headers });
    assert.ok(response.ok(), `${method} ${route}: HTTP ${response.status()}`);
    if (response.status() === 204) return {};
    return { data: (await response.json()).data, version: Number(response.headers()['x-input-version']) };
  }

  const starts = '/planning-runs';
  const streams = [];
  page.on('response', response => {
    const match = new URL(response.url()).pathname.match(/^\/api\/v1\/planning-runs\/(\d+)\/events$/);
    if (match) streams.push({ runId: match[1], status: response.status(), type: response.headers()['content-type'] });
  });
  const weekRoute = `/weeks/${week}/plan`;
  const tasks = new Map();
  let lastDraft;
  try {
    const authenticated = page.waitForRequest(request =>
      new URL(request.url()).pathname.startsWith('/api/v1/') && Boolean(request.headers().authorization));
    await Promise.all([authenticated, page.goto(origin + '/profile')]);
    const profile = await api('/profile', 'POST', {
      fullName: 'Đỗ An (mô phỏng)', timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60,
      maxDailyMinutes: fixture.dailyCap, preferredPeriod: 'MORNING', sleepStartMinute: 1380, wakeMinute: 420,
    });
    let inputVersion = profile.data.inputVersion;
    const courses = [];
    for (let i = 1; i <= fixture.courseCount; i++) {
      const course = await api('/courses', 'POST', { name: `Chuyên đề mô phỏng ${i}`, code: `T05-${i}`, color: '#2563EB' });
      courses.push(course.data.id);
      inputVersion = course.version;
    }
    for (let i = 1; i <= fixture.taskCount; i++) {
      const title = `Bài thực hành mô phỏng ${String(i).padStart(2, '0')}`;
      const task = await api('/tasks', 'POST', { title, courseId: courses[(i - 1) % courses.length],
        deadlineAt: fixture.deadline, estimatedMinutes: fixture.minutesPerTask, importance: 3, type: 'PROJECT',
      }, inputVersion);
      tasks.set(task.data.id, title);
      inputVersion = task.version;
    }
    write('fixture.json', { courses, tasks: Object.fromEntries(tasks), inputVersion });

    for (const row of generate) {
      // Each sample starts with a clean draft pointer and unchanged catalog.
      await page.goto(origin + `/planner?week=${week}`);
      const target = button('Tạo bản nháp', page.locator('.sf-planner__config'));
      await experiment(row, page, async () => {
        await arm(target, 'generate');
        const accepted = page.waitForResponse(response => new URL(response.url()).pathname === '/api/v1' + starts
          && response.request().method() === 'POST');
        const [response] = await Promise.all([accepted, target.click()]);
        const receipt = (await response.json()).data;
        row.httpStatus = response.status();
        assert.equal(row.httpStatus, 202, 'admission HTTP status');
        row.receipt = { runId: receipt.runId, status: receipt.status, weekStart: receipt.weekStart };
        assert.match(String(receipt.runId), /^\d+$/);
        assert.equal(receipt.weekStart, week);
        const ready = button('Xem bản nháp', page.locator('.run-progress'));
        try {
          await ready.click({ timeout: 65_000 });
          await page.waitForFunction(() => window.w11Timing.frames.some(frame => !frame.covered), undefined, { timeout: 4000 });
        } finally {
          row.probe = await finish(page);
          row.sse = streams.filter(stream => stream.runId === String(receipt.runId));
          // A GET after the UI wait verifies persisted terminal state independent of SSE.
          const { data: terminal } = await api(starts + '/' + receipt.runId);
          row.poll = { runId: terminal.runId, status: terminal.status, revisionId: terminal.revisionId, errorCode: terminal.errorCode };
          row.server = query(`SELECT JSON_OBJECT('revisionId',revision_id, 'status',status,
            'acceptedAt',JSON_UNQUOTE(JSON_EXTRACT(policy_json,'$.acceptedAt')),
            'createdAtUtc',DATE_FORMAT(created_at,'%Y-%m-%dT%H:%i:%s.%fZ'),
            'claimedAtUtc',DATE_FORMAT(claimed_at,'%Y-%m-%dT%H:%i:%s.%fZ'),
            'terminalAtUtc',DATE_FORMAT(updated_at,'%Y-%m-%dT%H:%i:%s.%fZ'),
            'queueMs',TIMESTAMPDIFF(MICROSECOND,created_at,claimed_at)/1000,
            'acceptedToTerminalMs',TIMESTAMPDIFF(MICROSECOND,created_at,updated_at)/1000,
            'executionLimitMs',TIMESTAMPDIFF(MICROSECOND,created_at,deadline_at)/1000,
            'computeDeadline',JSON_UNQUOTE(JSON_EXTRACT(policy_json,'$.computeDeadline')),
            'computeMs',JSON_EXTRACT(terminal_json,'$.computeMillis'),
            'terminalElapsedMs',JSON_EXTRACT(terminal_json,'$.elapsedMillis'))
            FROM planning_run WHERE id=${receipt.runId}`)[0];
        }
        assert.equal(String(row.poll.runId), String(receipt.runId));
        assert.equal(row.poll.status, 'SUCCEEDED');
        assert.equal(row.server.status, row.poll.status);
        assert.equal(row.server.revisionId, row.poll.revisionId);
        assert.ok(row.sse.some(stream => stream.status === 200 && stream.type?.startsWith('text/event-stream')));
        const acceptedMs = Number(row.server.acceptedAt) * 1000;
        const computeDeadlineMs = Number(row.server.computeDeadline) * 1000;
        assert.ok(Math.abs(acceptedMs - Date.parse(row.server.createdAtUtc)) < 1.01, 'policy/DB admission clocks');
        assert.ok(Math.abs(computeDeadlineMs - acceptedMs - 55_000) < 0.01, '55 s compute budget');
        assert.equal(row.server.executionLimitMs, 60_000);
        assert.ok(row.server.queueMs >= 0 && row.server.queueMs <= row.server.acceptedToTerminalMs);
        assert.ok(Number.isFinite(row.server.computeMs) && row.server.queueMs + row.server.computeMs <= 55_000);
        assert.ok(row.server.acceptedToTerminalMs < 60_000);
        const { data: pointers } = await api(weekRoute);
        assert.equal(pointers.activeRevisionId, null);
        assert.equal(pointers.draftRevisionId, row.poll.revisionId);
        const { data: draft } = await api(`/plans/${pointers.planId}/revisions/${pointers.draftRevisionId}`);
        assert.equal(draft.revisionId, row.poll.revisionId);
        assert.equal(draft.state, 'DRAFT');
        assert.equal(draft.summary.provenance, 'RULE_BASED');
        checkDraft(row, draft, fixture, tasks, local);
        lastDraft = draft;
      });
      write('generate-raw.json', generate);
      if (!lastDraft || row.error) break;
      if (row.cohort !== 'instrumentation') {
        await api(`/plans/${lastDraft.planId}/revisions/${lastDraft.revisionId}/discard`, 'POST', undefined, lastDraft.inputVersion);
        lastDraft = undefined;
      }
    }

    assert.ok(lastDraft, 'Generate fixture required for PERF-02');
    await picture('draft-smoke');
    await api(`/plans/${lastDraft.planId}/revisions/${lastDraft.revisionId}/apply`, 'POST', undefined, lastDraft.inputVersion);
    const ordered = [...lastDraft.sessions].sort((a, b) => Date.parse(a.endAt) - Date.parse(b.endAt));
    assert.ok(ordered.length >= checkIns.length);
    for (const [index, row] of checkIns.entries()) {
      const session = ordered[index];
      row.logicalSessionId = session.logicalSessionId;
      row.revisionId = lastDraft.revisionId;
      await experiment(row, page, async () => {
        const later = Date.parse(session.endAt) + 60_000;
        const clock = process.env.W11_CLOCK_FILE;
        fs.writeFileSync(clock + '.next', String(later - Date.now()));
        fs.renameSync(clock + '.next', clock);
        await page.clock.setFixedTime(later);
        await page.goto(origin + '/calendar');
        await page.locator('button.sf-cal-block').filter({ hasText: tasks.get(session.taskId) })
          .filter({ hasText: local(session.startAt) + '–' + local(session.endAt) }).click();
        const details = page.locator('.sf-session-details');
        let target = button('Hoàn thành', details);
        if (row.outcome === 'PARTIALLY_COMPLETED') {
          await button('Hoàn thành một phần', details).click();
          const dialog = page.getByRole('dialog', { name: 'Check-in phiên học' });
          await dialog.getByLabel('Số phút thực tế đã học').fill('25');
          await dialog.getByLabel('Ước lượng số phút còn lại').fill('35');
          target = button('Lưu tiến độ', dialog);
        }
        await arm(target, 'check-in');
        const reply = page.waitForResponse(response =>
          new URL(response.url()).pathname.endsWith(`/sessions/${row.logicalSessionId}/check-in`)
          && response.request().method() === 'POST');
        const [response] = await Promise.all([reply, target.click()]);
        row.httpStatus = response.status();
        assert.equal(row.httpStatus, 201);
        const { data } = await response.json();
        row.receipt = { logicalSessionId: data.logicalSessionId, outcome: data.outcome,
          actualMinutes: data.actualMinutes, creditedMinutes: data.creditedMinutes, remainingAfter: data.remainingAfter };
        const actual = row.outcome === 'COMPLETED' ? 60 : 25;
        assert.deepEqual(row.receipt, { logicalSessionId: session.logicalSessionId, outcome: row.outcome,
          actualMinutes: actual, creditedMinutes: actual, remainingAfter: 60 - actual });
        await page.waitForFunction(() => window.w11Timing.frames.length > 0, undefined, { timeout: 4000 });
        row.probe = await finish(page);
        const [frame] = row.probe.frames;
        assert.equal(frame.text, `Đã ghi nhận ${actual} phút học. Công việc còn ${60 - actual} phút.`);
        row.confirmedUiMs = frame.at - row.probe.clickAt;
        assert.ok(row.confirmedUiMs >= 0);
        row.ledger = query(`SELECT JSON_ARRAY(outcome,actual_minutes,credited_minutes,remaining_after)
          FROM session_check_in WHERE logical_session_id=${session.logicalSessionId}`);
        assert.deepEqual(row.ledger, [[row.outcome, actual, actual, 60 - actual]]);
        row.status = row.confirmedUiMs < 500 ? 'PASS' : 'FAIL';
      });
      if (row.error) row.status = 'FAIL';
      write('check-in-raw.json', checkIns);
    }
    await picture('confirmed-check-in');
  } finally {
    const subset = checkIns.filter(row => row.cohort === 'measured');
    write('summary.json', {
      perf01Product: perf01Product(productSlots), perf01Instrumentation: generate.every(row => row.renderMs !== undefined && !row.error) ? 'PASS' : 'FAIL',
      perf02Measured: subset.every(row => row.status === 'PASS') ? 'PASS' : 'FAIL',
      perf02: checkIns.every(row => row.status === 'PASS') ? 'PASS' : 'FAIL',
      cohorts: Object.fromEntries([...new Set(checkInCohorts)].map(cohort => {
        const rows = checkIns.filter(row => row.cohort === cohort);
        return [cohort, { planned: rows.length, errors: rows.filter(row => row.error).length,
          violations: rows.filter(row => row.confirmedUiMs >= 500).length,
          confirmedUiMs: percentiles(rows.flatMap(row => row.confirmedUiMs === undefined ? [] : [row.confirmedUiMs])) }];
      })),
    });
    if (checkIns.some(row => row.status !== 'PASS')) process.exitCode = 1;
  }
}

function checkDraft(row, draft, fixture, tasks, local) {
  const frame = row.probe.frames.find(item => !item.covered);
  assert.equal(frame?.revisionId, draft.revisionId, 'first uncovered draft is the admitted run revision');
  row.renderMs = frame.at - row.probe.clickAt;
  assert.ok(row.renderMs >= 0 && row.renderMs <= 60_000);
  const covered = row.probe.frames.find(item => item.covered && item.revisionId === draft.revisionId);
  row.renderBehindModalMs = covered ? covered.at - row.probe.clickAt : null;
  const expected = draft.sessions.map(session => ({
    title: tasks.get(session.taskId), range: `${local(session.startAt)} – ${local(session.endAt)}`,
  }));
  const sorted = [...draft.sessions].sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
  const perDay = new Map();
  const allocatedTasks = new Set();
  assert.ok(expected.length >= 14);
  assert.deepEqual(frame.cards.map(card => ({ title: card.title, range: card.time.split(' · ')[1].split(' (')[0] })), expected);
  for (const [index, session] of sorted.entries()) {
    assert.ok(tasks.has(session.taskId) && !allocatedTasks.has(session.taskId));
    allocatedTasks.add(session.taskId);
    const start = Date.parse(session.startAt);
    const end = Date.parse(session.endAt);
    const day = new Date(start + 7 * 3_600_000).toISOString().slice(0, 10);
    assert.ok(day >= fixture.week && end <= Date.parse(fixture.deadline));
    assert.equal((end - start) / 60_000, fixture.minutesPerTask);
    if (index) assert.ok(start - Date.parse(sorted[index - 1].endAt) >= 15 * 60_000);
    perDay.set(day, (perDay.get(day) ?? 0) + fixture.minutesPerTask);
    assert.ok(perDay.get(day) <= fixture.dailyCap);
  }
  assert.equal(draft.summary.allocatedMinutes, sorted.length * fixture.minutesPerTask);
  row.oracle = { revisionId: draft.revisionId, sessions: sorted, dailyMinutes: Object.fromEntries(perDay) };
}

module.exports = { measure, arm, finish };
