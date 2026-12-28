const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright-core');

const { W11_UI: origin, W11_EVIDENCE: out, W11_FIXTURE_PASSWORD: password } = process.env;
const zone = 'Asia/Ho_Chi_Minh';
const fallbackDemo = process.env.W11_BROWSER_FALLBACK === '1';
const fallbackSuite = fallbackDemo ? require('./w11-fallback-browser.cjs') : null;
const week = fallbackSuite?.currentWeek(zone) ?? '2026-12-28';
const title = 'Phác thảo bản đồ thư viện';
const deadline = '2026-12-30T11:00:00Z';
const recurringBusy = [
  { title: 'Lớp thiết kế (mô phỏng)', hours: '10:00–11:00' },
  { title: 'Ca làm thư viện (mô phỏng)', hours: '15:00–17:00' },
];
const oneOffBusy = { title: 'Lịch hẹn cuối năm (mô phỏng)', hours: '18:00–19:00' };
const scenarios = [
  'Profile', 'Availability', 'Busy blocks before Apply / week switching', 'Course', 'Task', 'Generate / Draft / Warning',
  'E30 generated', 'Generate Apply', 'Manual edit', 'Pin', 'Check-in',
  'Replan / Diff / protected sessions', 'E30 changed and historical',
  'Replan Apply / Reload', 'Pinned conflict', 'Discard', 'Busy blocks owner isolation',
];
const report = Object.fromEntries(scenarios.map(name => [name, { status: 'NOT RUN' }]));
const apiCapture = [];
const oracle = [];
const checkpoints = {};
const mutations = [];
const evidence = file => path.join(out, file);
const write = (file, data) => fs.writeFileSync(evidence(file), JSON.stringify(data, null, 2));
const marker = (name, details) => oracle.push({ scenario: name, ...details });
const minutes = (start, end) => (Date.parse(end) - Date.parse(start)) / 60000;
const local = instant => new Intl.DateTimeFormat('en-GB', {
  timeZone: zone, hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
}).format(new Date(instant));
const tuple = ({ logicalSessionId, taskId, startAt, endAt, pinned, source }) =>
  [logicalSessionId, taskId, startAt, endAt, Boolean(pinned), source];
const comparison = rows => rows.map(tuple).sort((a, b) => a[0] - b[0]);
const check = (actual, expected, label) => assert.deepEqual(actual, expected, label);

function query(sql) {
  return execFileSync(process.env.W11_MYSQL, [
    '--no-defaults', '-h127.0.0.1', '-P' + process.env.W11_DB_PORT, '-ufixture',
    '--database=app_test', '--default-character-set=utf8mb4', '--raw', '-N', '-e', sql,
  ], { encoding: 'utf8' }).trim().split(/\r?\n/).filter(Boolean).map(JSON.parse);
}

function dbSnapshot() {
  return {
    plans: query("SELECT JSON_ARRAY(id, active_revision_id, draft_revision_id) FROM weekly_study_plan ORDER BY id"),
    revisions: query("SELECT JSON_ARRAY(id, state, source, base_active_revision_id, input_version) FROM plan_revision ORDER BY id"),
    profiles: query("SELECT JSON_ARRAY(preferred_period, input_version, ledger_version) FROM student_profile ORDER BY user_id"),
    tasks: query("SELECT JSON_ARRAY(id, course_id, estimated_minutes, remaining_minutes) FROM academic_task ORDER BY id"),
    busy: query("SELECT JSON_ARRAY(id, kind, weekday, local_date, start_minute, end_minute) FROM busy_block ORDER BY id"),
    courses: query("SELECT JSON_ARRAY(id, code, color) FROM course ORDER BY id"),
    progress: query("SELECT JSON_ARRAY(logical_session_id, executed_allocation_id, outcome, actual_minutes, credited_minutes, remaining_before, remaining_after) FROM session_check_in ORDER BY id"),
  };
}

function persistedRows(revisionId) {
  return query(`SELECT JSON_OBJECT('allocationId',id,'logicalSessionId',logical_session_id,
    'taskId',task_id,'startAt',DATE_FORMAT(start_at,'%Y-%m-%dT%H:%i:%sZ'),
    'endAt',DATE_FORMAT(end_at,'%Y-%m-%dT%H:%i:%sZ'),'pinned',pinned,'source',source,
    'reasonFacts',reason_facts,'explanationOriginRevisionId',explanation_origin_revision_id)
    FROM plan_session WHERE revision_id=${revisionId} ORDER BY logical_session_id`);
}

function explanationOracle(data, row, preference, manual = false) {
  check(data.status, 'GROUNDED', 'explanation status');
  const duration = minutes(row.startAt, row.endAt);
  const beforeDeadline = minutes(row.endAt, deadline);
  const sentences = data.text.split('.').filter(sentence => sentence.trim());
  assert.ok(sentences.length >= 1 && sentences.length <= 2);
  assert.ok(data.text.trim().split(/\s+/).length >= 20 && data.text.trim().split(/\s+/).length <= 60);
  assert.ok(data.text.includes(`trước hạn nộp ${beforeDeadline} phút`));
  if (manual) assert.ok(data.text.includes('Bạn đã đổi giờ học'));
  else assert.ok(data.text.includes(`kéo dài ${duration} phút`));
  const hour = Number(local(row.startAt).slice(0, 2));
  const matched = preference === 'MORNING' ? hour >= 6 && hour < 12 : hour >= 12 && hour < 18;
  assert.equal(data.text.includes('bạn ưu tiên'), matched);
  if (matched) assert.ok(data.text.includes(preference === 'MORNING' ? 'buổi sáng' : 'buổi chiều'));
  const distance = data.factors?.find(factor => factor.code === 'DEADLINE_DISTANCE');
  check(distance?.minutesBeforeDeadline, beforeDeadline, 'deadline distance factor');
  return { data, duration, beforeDeadline, preference, matched, source: row.source, manual };
}

async function main() {
  assert.match(origin, /^http:\/\/127\.0\.0\.1:\d+$/);
  assert.ok(out && password);
  const browser = await chromium.launch({
    executablePath: process.env.W2_TEST_CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
    headless: true,
  });
  async function localContext() {
    const isolated = await browser.newContext({
      viewport: { width: 1366, height: 1000 }, timezoneId: zone, locale: 'vi-VN', reducedMotion: 'reduce',
    });
    await isolated.route('**/*', async route => {
      if (new URL(route.request().url()).origin === origin) await route.continue();
      else await route.abort();
    });
    return isolated;
  }
  const context = await localContext();
  const page = await context.newPage();
  page.setDefaultTimeout(12000);
  let authorization;
  let current;
  const networkErrors = [];
  page.on('pageerror', error => networkErrors.push(error.name));
  page.on('request', request => {
    const pathname = new URL(request.url()).pathname;
    if (!pathname.startsWith('/api/v1/')) return;
    authorization = request.headers().authorization || authorization;
    if (!pathname.startsWith('/api/v1/auth/') && request.method() !== 'GET') {
      mutations.push([current, request.method(), pathname]);
    }
  });
  const picture = (name) => page.screenshot({ path: evidence(name + '.png'), fullPage: true });
  const button = (name, scope = page) => scope.getByRole('button', { name, exact: true });
  const readResponse = async (response, source, route, method) => {
    const payload = response.status() === 204 ? null : await response.json();
    const captured = {
      scenario: current, source, route, method, status: response.status(),
      inputVersion: (await response.allHeaders?.() ?? response.headers())['x-input-version'],
      data: payload?.data, errorCode: payload?.error?.code,
    };
    apiCapture.push(captured);
    return captured;
  };
  const action = async (suffix, method, click, expected) => {
    const response = page.waitForResponse(res => {
      const pathname = new URL(res.url()).pathname;
      return pathname.startsWith('/api/v1/') && pathname.endsWith(suffix) && res.request().method() === method;
    });
    const [result] = await Promise.all([response, click()]);
    const captured = await readResponse(result, 'browser', new URL(result.url()).pathname, method);
    if (expected) check(captured.status, expected, suffix);
    else assert.ok(captured.status >= 200 && captured.status < 300, suffix + ' returned ' + captured.status);
    return captured.data;
  };
  const get = async route => {
    assert.ok(authorization, 'authenticated browser traffic');
    const url = '/api/v1' + route;
    const res = await context.request.get(origin + url, { headers: { authorization } });
    const captured = await readResponse(res, 'read-only probe', url, 'GET');
    check(captured.status, 200, route);
    return captured.data;
  };
  const step = async (name, run, independent = false) => {
    current = name;
    try {
      await run();
      report[name] = { status: 'PASS' };
      console.log('PASS', name);
    } catch (error) {
      report[name] = { status: 'FAIL', reason: error.message };
      if (!independent) throw error;
      console.error('FAIL', name, error.message);
      await picture(`failure-${scenarios.indexOf(name) + 1}`).catch(() => {});
      await page.keyboard.press('Escape');
    }
  };
  const goto = route => page.goto(origin + route);
  const weekState = () => get(`/weeks/${week}/plan`);
  const revision = (id, rev) => get(`/plans/${id}/revisions/${rev}`);
  const explainRoute = (rev, row) => `/plans/${rev.planId}/revisions/${rev.revisionId}/sessions/${row.logicalSessionId}/explanation`;
  const draftGrid = page.locator('.sf-planner__review-grid');
  const config = page.locator('.sf-planner__config');
  const modal = page.locator('.run-progress');
  const activeUi = page.getByRole('region', { name: 'Kế hoạch đang áp dụng' });
  const planner = () => goto('/planner?week=' + week);
  const explanationRow = (panel, row) => panel.locator('article.sf-session-card').filter({
    has: page.getByText(new RegExp(local(row.startAt) + '\\s*–\\s*' + local(row.endAt))),
  });
  const busyBlocks = target => target.locator('.sf-cal-block--busy');

  async function registerAndLogin(target, username) {
    if (!fallbackDemo) await target.clock.setFixedTime(new Date('2026-12-28T00:00:00Z'));
    await target.goto(origin + '/login');
    await target.getByRole('link', { name: /Chưa có tài khoản/ }).click();
    await target.getByRole('heading', { name: 'Đăng ký StudyFlow' }).waitFor();
    await target.getByLabel('Tên đăng nhập').fill(username);
    const registrationPasswords = target.locator('input[autocomplete="new-password"]');
    await registrationPasswords.nth(0).fill(password);
    await registrationPasswords.nth(1).fill(password);
    await button('Tạo tài khoản', target).click();
    await target.waitForURL(url => url.pathname === '/login');
    await target.getByLabel('Tên đăng nhập').fill(username);
    await target.getByLabel('Mật khẩu').fill(password);
    await button('Đăng nhập', target).click();
    await target.waitForURL(url => url.pathname !== '/login');
  }

  async function assertBusyBlocks(expected) {
    for (const block of expected) {
      const item = busyBlocks(page).filter({ has: page.getByText(block.title + ' (Bận)', { exact: true }) });
      await item.getByText(block.hours, { exact: true }).waitFor({ state: 'visible' });
      await item.scrollIntoViewIfNeeded();
      assert.ok(await item.isVisible(), 'visible busy block: ' + block.title);
    }
    check(await busyBlocks(page).count(), expected.length, 'no unexpected busy blocks in the grid');
    marker(current, { renderedBusyBlocks: expected });
  }

  async function matchState(label) {
    const api = await weekState();
    const db = dbSnapshot();
    if (api.planId) check(db.plans, [[api.planId, api.activeRevisionId, api.draftRevisionId]], label + ' pointers');
    else check(db.plans, [], label + ' plan absent');
    const allocations = {};
    for (const revisionId of [api.activeRevisionId, api.draftRevisionId].filter(Boolean)) {
      const loaded = await revision(api.planId, revisionId);
      const rows = persistedRows(revisionId);
      check(comparison(loaded.sessions), comparison(rows), label + ' allocations');
      check(db.revisions.find(row => row[0] === revisionId)?.slice(1),
        [loaded.state, loaded.source, loaded.baseActiveRevisionId, loaded.inputVersion], label + ' revision');
      allocations[revisionId] = rows;
    }
    checkpoints[label] = { api, db, allocations };
    return api;
  }

  async function busy(name, start, end, day) {
    const opener = button('Thêm khung bận', page.locator('.sf-avail-api'));
    await opener.click();
    const drawer = page.locator('.availability-drawer');
    await drawer.getByLabel('Tên hoạt động').fill(name);
    if (typeof day === 'number') await drawer.getByLabel('Thứ trong tuần').selectOption(String(day));
    else {
      await drawer.locator('input[value="ONE_OFF"]').check();
      await selectDecemberDate(drawer, day);
    }
    await drawer.getByRole('textbox', { name: 'Bắt đầu', exact: true }).fill(start);
    await drawer.getByRole('textbox', { name: 'Kết thúc', exact: true }).fill(end);
    const receipt = await action('/availability/blocks', 'POST', () => button('Thêm khung bận', drawer).click());
    await drawer.waitFor({ state: 'hidden' });
    return receipt;
  }

  async function begin(mode) {
    const receipt = await action('/planning-runs', 'POST', () => button(
      mode === 'GENERATE' ? 'Tạo bản nháp' : 'Tái lập lịch tuần', config).click(), 202);
    check(receipt.mode, mode, 'run mode');
    return receipt;
  }

  async function draftFor(run, name) {
    await button('Xem bản nháp', modal).waitFor({ timeout: 65000 });
    await picture(name + '-progress');
    await button('Xem bản nháp', modal).click();
    await draftGrid.waitFor();
    const terminal = await get('/planning-runs/' + run.runId);
    check(terminal.status, 'SUCCEEDED', 'run terminal status');
    const pointers = await matchState(name);
    check(pointers.draftRevisionId, terminal.revisionId, 'published revision');
    const draft = await revision(pointers.planId, pointers.draftRevisionId);
    await page.getByRole('heading', { name: `Các phiên đề xuất (${draft.sessions.length})`, exact: true }).waitFor();
    await picture(name);
    return draft;
  }

  async function apply(draft, before, name) {
    const writes = mutations.filter(row => row[2].endsWith('/apply')).length;
    await button('Áp dụng').click();
    const dialog = page.getByRole('dialog', { name: 'Xác nhận áp dụng kế hoạch tuần' });
    await dialog.waitFor();
    await dialog.getByText(before === null
      ? 'Bản nháp sẽ trở thành kế hoạch đầu tiên được áp dụng cho tuần này sau khi bạn xác nhận.'
      : 'Phiên bản nháp sẽ thay thế phiên bản đang áp dụng của tuần này sau khi bạn xác nhận.', { exact: true }).waitFor();
    await picture(name + '-confirm');
    const pending = await matchState(name + '-before-confirm');
    check(pending.activeRevisionId, before, 'active before confirmation');
    check(pending.draftRevisionId, draft.revisionId, 'draft before confirmation');
    check(mutations.filter(row => row[2].endsWith('/apply')).length, writes, 'no Apply before confirmation');
    const receipt = await action('/apply', 'POST', () => button('Áp dụng kế hoạch', dialog).click());
    check(receipt.revisionId, draft.revisionId, 'Apply receipt');
    await draftGrid.waitFor({ state: 'hidden' });
    await activeUi.waitFor();
    check(await activeUi.getByText(/xác nhận áp dụng bản nháp/).count(), 0, 'no draft guidance in Active after Apply');
    const applied = await matchState(name);
    check([applied.activeRevisionId, applied.draftRevisionId], [draft.revisionId, null], 'Apply pointers');
    await picture(name);
  }

  const slot = row => page.locator('button.sf-cal-block').filter({ hasText: title })
    .filter({ hasText: local(row.startAt) + '–' + local(row.endAt) });
  const details = page.locator('.sf-session-details');
  async function selectDecemberDate(scope, day) {
    assert.match(day, /^2026-12-\d\d$/);
    const date = scope.getByLabel('Ngày', { exact: true });
    await date.click();
    await page.getByRole('gridcell').filter({
      has: page.getByText(String(Number(day.slice(-2))), { exact: true }),
    }).click();
    check(await date.inputValue(), '12/' + day.slice(-2) + '/2026', 'picker day');
  }
  async function edit(row, values) {
    await slot(row).click();
    await button('Chỉnh sửa phiên', details).click();
    const dialog = page.getByRole('dialog', { name: 'Chi tiết & chỉnh sửa phiên học' });
    if (values.date) await selectDecemberDate(dialog, values.date);
    if (values.pin) await dialog.getByRole('checkbox').check();
    await picture(values.pin ? '08-pin-editor' : '07-manual-editor');
    await action('/sessions/' + row.logicalSessionId, 'PATCH', () => button('Cập nhật lịch đang dùng', dialog).click());
    await dialog.waitFor({ state: 'hidden' });
  }

  async function showExplanation(locator, rev, row, name) {
    const route = explainRoute(rev, row);
    const reply = await action(route, 'GET', () => button('Lý do xếp lịch', locator).click(), 200);
    const dialog = page.getByRole('dialog', { name: 'Lý do xếp lịch' });
    const displayed = await dialog.locator('.sf-explain__text').innerText();
    const inMinutes = displayed.replace(/(?:(\d+) ngày(?: (\d+) giờ)?|(\d+) giờ)(?: (\d+) phút)?/g,
      (_, days, dayHours, hours, minutes) => `${Number(days ?? 0) * 1440 + Number(dayHours ?? hours ?? 0) * 60 + Number(minutes ?? 0)} phút`);
    check(inMinutes, reply.text, 'displayed explanation matches the response');
    await picture(name);
    await button('Đóng', dialog).click();
    return reply;
  }

  let course, task, generated, first, oldSecond, oldExplanation, edited, pinned, base, proposal, actual;
  try {
    write('browser.json', {
      version: browser.version(), viewport: page.viewportSize(), timezone: zone,
      migrations: query("SELECT JSON_ARRAY(version, checksum, success) FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank"),
    });
    await registerAndLogin(page, 'w11_simulated_student');

    if (fallbackDemo) {
      await fallbackSuite.demo({
        page, context, origin, zone, week, evidence, write, query, button, local,
        authorization: () => authorization, planner, begin, draftFor, revision, get,
        matchState, apply, modal, draftGrid, activeUi, picture, mutations, apiCapture, checkpoints, marker,
        setScenario: name => { current = name; },
      });
      check(networkErrors, [], 'browser runtime errors');
      return;
    }

    if (process.env.W11_BROWSER_NFR === '1') {
      await require('./w11-nfr-browser.cjs').measure({
        page, context, origin, week, query, button, write, picture, local,
        authorization: () => authorization,
      });
      return;
    }

    await step('Profile', async () => {
      await goto('/profile');
      await page.getByLabel('Họ và tên').fill('Trần An Nhiên (mô phỏng)');
      await page.getByLabel('Thời lượng phiên học mong muốn', { exact: false }).fill('60');
      await page.getByLabel('Số giờ học tối đa', { exact: false }).fill('3');
      await page.getByLabel('Khung giờ học ưa thích').selectOption('MORNING');
      await action('/profile', 'POST', () => button('Lưu thay đổi').click());
      await page.getByText('Đã lưu hồ sơ học tập').waitFor();
      const saved = await get('/profile');
      check([saved.targetSessionMinutes, saved.maxDailyMinutes, saved.preferredPeriod], [60, 180, 'MORNING'], 'profile');
      check(dbSnapshot().profiles[0][0], 'MORNING', 'stored preference');
      await picture('01-profile');
    });
    await step('Availability', async () => {
      await goto('/availability');
      await busy('Lớp thiết kế (mô phỏng)', '10:00', '11:00', 1);
      await busy('Ca làm thư viện (mô phỏng)', '15:00', '17:00', 2);
      await busy(oneOffBusy.title, '18:00', '19:00', '2026-12-31');
      await page.getByText('Lớp thiết kế (mô phỏng)', { exact: true }).first().waitFor();
      await page.getByText('Ca làm thư viện (mô phỏng)', { exact: true }).first().waitFor();
      check(dbSnapshot().busy.map(row => row.slice(1)), [
        ['WEEKLY', 1, null, 600, 660], ['WEEKLY', 2, null, 900, 1020],
        ['ONE_OFF', null, '2026-12-31', 1080, 1140],
      ], 'stored busy slots');
      await picture('02-availability');
    });
    await step('Busy blocks before Apply / week switching', async () => {
      await goto('/calendar');
      check((await weekState()).activeRevisionId, null, 'busy grid before any Apply');
      await assertBusyBlocks([...recurringBusy, oneOffBusy]);
      await picture('02-week-grid-no-active');
      await button('Tuần sau').click();
      await page.getByText('Tuần 04/01 – 10/01/2027', { exact: true }).waitFor();
      await assertBusyBlocks(recurringBusy);
      await picture('02-week-grid-next');
      await button('Tuần trước').click();
      await assertBusyBlocks([...recurringBusy, oneOffBusy]);
    });
    await step('Course', async () => {
      await goto('/courses');
      await page.getByLabel('Tên môn học').fill('Thiết kế thông tin');
      await page.getByLabel('Mã môn học', { exact: false }).fill('TK11');
      course = await action('/courses', 'POST', () => button('Thêm môn').click());
      await page.getByRole('region', { name: 'Danh sách môn học' }).getByText(course.name).waitFor();
      check(dbSnapshot().courses[0].slice(0, 2), [course.id, 'TK11'], 'stored course');
      await picture('03-course');
    });
    await step('Task', async () => {
      await goto('/tasks');
      await button('Tạo công việc').click();
      const dialog = page.getByRole('dialog', { name: 'Tạo công việc' });
      await dialog.getByLabel('Tên công việc').fill(title);
      await dialog.getByLabel('Môn học').selectOption(String(course.id));
      await dialog.getByLabel('Phân loại').selectOption('PROJECT');
      const deadlineInput = dialog.getByLabel('Hạn chót (giờ Việt Nam)', { exact: true });
      await deadlineInput.fill('12/30/2026, 18:00');
      await deadlineInput.press('Enter');
      await dialog.getByLabel('Thời gian ước lượng (giờ)').fill('3.25');
      await dialog.getByLabel('Mức độ quan trọng').fill('4');
      task = await action('/tasks', 'POST', () => button('Tạo công việc', dialog).click());
      await page.getByText(title, { exact: true }).first().waitFor();
      check(task.deadlineAt, deadline, 'deadline from UI');
      check(dbSnapshot().tasks, [[task.id, course.id, 195, 195]], 'stored task effort');
      await picture('04-task');
    });
    await step('Generate / Draft / Warning', async () => {
      await planner();
      check((await matchState('before-generate')).activeRevisionId, null, 'no initial active');
      generated = await draftFor(await begin('GENERATE'), '05-generate');
      check((await weekState()).activeRevisionId, null, 'Generate never activates');
      check(generated.summary.provenance, 'RULE_BASED', 'offline provenance');
      await draftGrid.getByText('Một số công việc chưa được xếp lịch', { exact: true }).waitFor();
      const ordered = [...generated.sessions].sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
      [first, oldSecond] = ordered;
      assert.ok(oldSecond, 'fixture needs two sessions');
      let allocated = 0;
      const perDay = {};
      for (const [index, row] of ordered.entries()) {
        const start = Date.parse(row.startAt);
        const end = Date.parse(row.endAt);
        const duration = minutes(row.startAt, row.endAt);
        const date = new Date(start + 7 * 3600000).toISOString().slice(0, 10);
        assert.ok(start >= Date.parse('2026-12-28T00:00Z') && end <= Date.parse(deadline));
        assert.ok(duration >= 30 && duration <= 180);
        if (index) assert.ok(minutes(ordered[index - 1].endAt, row.startAt) >= 15);
        for (const [busyDate, from, to] of [[week, '03:00', '04:00'], ['2026-12-29','08:00','10:00']]) {
          assert.ok(end <= Date.parse(`${busyDate}T${from}Z`) || start >= Date.parse(`${busyDate}T${to}Z`));
        }
        perDay[date] = (perDay[date] ?? 0) + duration;
        assert.ok(perDay[date] <= 180);
        allocated += duration;
      }
      check([generated.summary.allocatedMinutes, generated.summary.shortfallMinutes], [allocated, 195 - allocated], 'demand accounting');
      assert.ok(allocated < 195);
      marker(current, { allocated, perDay, shortfall: 195 - allocated });
    });
    await step('E30 generated', async () => {
      for (const [index, row] of [first, oldSecond].entries()) {
        const reply = await showExplanation(explanationRow(draftGrid, row), generated, row, '06-generated-explanation-' + index);
        marker(current, explanationOracle(reply, row, 'MORNING'));
        if (index === 1) oldExplanation = reply;
      }
    }, true);
    await step('Generate Apply', () => apply(generated, null, '06-generate-apply'));
    await step('Manual edit', async () => {
      await goto('/calendar');
      await slot(first).waitFor();
      await picture('07-week-grid');
      await assertBusyBlocks([...recurringBusy, oneOffBusy]);
      await edit(oldSecond, { date: '2026-12-29' });
      const state = await matchState('07-manual-active');
      assert.notEqual(state.activeRevisionId, generated.revisionId);
      const rev = await revision(state.planId, state.activeRevisionId);
      edited = rev.sessions.find(row => row.logicalSessionId === oldSecond.logicalSessionId);
      const nextDay = instant => new Date(Date.parse(instant) + 86400000).toISOString().replace('.000Z', 'Z');
      check(tuple(edited), [oldSecond.logicalSessionId, task.id, nextDay(oldSecond.startAt), nextDay(oldSecond.endAt), false, 'MANUAL'], 'manual move');
      check(dbSnapshot().tasks[0][3], 195, 'manual move does not credit effort');
    });
    await step('Pin', async () => {
      await edit(edited, { pin: true });
      const state = await matchState('08-pinned');
      base = await revision(state.planId, state.activeRevisionId);
      pinned = base.sessions.find(row => row.logicalSessionId === edited.logicalSessionId);
      check(tuple(pinned), [...tuple(edited).slice(0, 4), true, 'MANUAL'], 'pin preserves interval and logical ID');
      await slot(pinned).locator('[title="Đã khóa"]').waitFor();
      await picture('08-pinned');
    });
    await step('Check-in', async () => {
      const later = new Date(Date.parse(first.endAt) + 60000);
      const clock = process.env.W11_CLOCK_FILE;
      fs.writeFileSync(clock + '.next', String(later.valueOf() - Date.now()));
      fs.renameSync(clock + '.next', clock);
      await page.clock.setFixedTime(later);
      await page.reload();
      await slot(first).click();
      await button('Hoàn thành một phần', details).click();
      const dialog = page.getByRole('dialog', { name: 'Check-in phiên học' });
      await dialog.getByLabel('Số phút thực tế đã học').fill('25');
      await dialog.getByLabel('Ước lượng số phút còn lại').fill('170');
      await picture('09-check-in');
      actual = await action('/check-in', 'POST', () => button('Lưu tiến độ', dialog).click(), 201);
      check([actual.logicalSessionId, actual.actualMinutes, actual.creditedMinutes, actual.remainingAfter],
        [first.logicalSessionId, 25, 25, 170], 'Check-in receipt');
      await dialog.waitFor({ state: 'hidden' });
      const metrics = await get(`/weeks/${week}/progress`);
      await page.getByText('25 phút từ các phiên hoàn thành một phần', { exact: true }).waitFor();
      check([metrics.actualMinutes, metrics.partialActualMinutes], [25, 25], 'progress API');
      check(dbSnapshot().progress, [[first.logicalSessionId, actual.executedAllocationId, 'PARTIALLY_COMPLETED', 25, 25, 195, 170]], 'one ledger row');
      check((await matchState('09-checked-in')).activeRevisionId, base.revisionId, 'Check-in keeps revision');
      await picture('09-checked-in');
    });
    await step('Replan / Diff / protected sessions', async () => {
      await goto('/profile');
      await page.getByLabel('Khung giờ học ưa thích').selectOption('AFTERNOON');
      await action('/profile', 'PATCH', () => button('Lưu thay đổi').click());
      await planner();
      proposal = await draftFor(await begin('REPLAN'), '10-replan');
      check((await weekState()).activeRevisionId, base.revisionId, 'replan keeps active');
      check(proposal.baseActiveRevisionId, base.revisionId, 'diff base');
      const diff = page.getByRole('region', { name: 'Thay đổi lịch' });
      await diff.getByText(`Bản gốc #${base.revisionId} · Bản nháp #${proposal.revisionId}`).waitFor();
      await diff.getByText(`Thêm ${proposal.diff.added.length} · Bỏ ${proposal.diff.removed.length} · Giữ nguyên ${proposal.diff.unchanged.length}`).waitFor();
      const protectedRows = base.sessions.filter(row => row.pinned || Date.parse(row.startAt) <= Date.parse(first.endAt) + 60000);
      check(protectedRows.length, 2, 'checked-in and pinned fixture rows');
      const preserved = proposal.sessions.filter(row => protectedRows.some(old => old.logicalSessionId === row.logicalSessionId));
      check(comparison(preserved), comparison(protectedRows), 'all protected tuple fields');
      const newlyAllocated = proposal.sessions.filter(row => !protectedRows.some(old => old.logicalSessionId === row.logicalSessionId));
      assert.ok(newlyAllocated.length && proposal.diff.added.length && proposal.diff.removed.length);
      check(dbSnapshot().tasks[0][3], 170, 'replan does not credit effort');
      for (const panel of [activeUi, draftGrid]) {
        const checkedIn = explanationRow(panel, first);
        await checkedIn.getByText('Một phần', { exact: true }).waitFor();
        await checkedIn.getByText('25 phút', { exact: true }).waitFor();
      }
      const sessionTotal = proposal.sessions.reduce((total, row) => total + minutes(row.startAt, row.endAt), 0);
      check([sessionTotal, proposal.summary.demandMinutes, proposal.summary.allocatedMinutes], [230, 170, 170], 'session total vs remaining demand');
      await draftGrid.getByText('Tổng thời lượng các phiên: 3 giờ 50 phút.', { exact: true }).waitFor();
      await draftGrid.locator('dl > div').filter({ hasText: 'Đã xếp cho nhu cầu còn lại' })
        .getByText('2 giờ 50 phút', { exact: true }).waitFor();
      marker(current, { sessionTotal, remainingDemand: proposal.summary.demandMinutes, partialActualMinutes: 25 });
      marker(current, { protected: comparison(protectedRows), preserved: comparison(preserved), diff: proposal.diff });
      await diff.scrollIntoViewIfNeeded();
      await picture('10-diff');
    });
    await step('E30 changed and historical', async () => {
      const historical = await get(explainRoute(generated, oldSecond));
      check(historical, oldExplanation, 'old revision text and facts survive edit and preference change');
      marker(current, explanationOracle(historical, oldSecond, 'MORNING'));
      const manuallyMoved = await showExplanation(explanationRow(activeUi, pinned), base, pinned, '11-manual-explanation');
      marker(current, explanationOracle(manuallyMoved, pinned, 'MORNING', true));
      const newRow = proposal.sessions.find(row => proposal.diff.added.includes(row.logicalSessionId));
      assert.ok(newRow);
      const reply = await showExplanation(explanationRow(draftGrid, newRow), proposal, newRow, '11-replan-explanation');
      marker(current, explanationOracle(reply, newRow, 'AFTERNOON'));
    }, true);
    await step('Replan Apply / Reload', async () => {
      await apply(proposal, base.revisionId, '12-replan-apply');
      await page.reload();
      await activeUi.getByRole('heading', { name: 'Kế hoạch đang áp dụng' }).waitFor();
      const reloaded = await matchState('12-reloaded');
      check([reloaded.activeRevisionId, reloaded.draftRevisionId], [proposal.revisionId, null], 'reload pointers');
      const active = await revision(reloaded.planId, reloaded.activeRevisionId);
      check(comparison(active.sessions), comparison(proposal.sessions), 'reload allocations');
      check(active.sessions.find(row => row.logicalSessionId === first.logicalSessionId).checkIn.actualMinutes, 25, 'reload check-in');
      check(dbSnapshot().progress.length, 1, 'reload ledger');
      const checkedIn = explanationRow(activeUi, first);
      await checkedIn.getByText('Một phần', { exact: true }).waitFor();
      await checkedIn.getByText('25 phút', { exact: true }).waitFor();
      check(await activeUi.getByText(/xác nhận áp dụng bản nháp/).count(), 0, 'no draft guidance in reloaded Active');
      await picture('12-reloaded-planner');
      await goto('/calendar');
      await page.getByText('25 phút từ các phiên hoàn thành một phần', { exact: true }).waitFor();
      await slot(pinned).locator('[title="Đã khóa"]').waitFor();
      await assertBusyBlocks([...recurringBusy, oneOffBusy]);
      await picture('12-reloaded-calendar');
    });
    await step('Pinned conflict', async () => {
      await goto('/availability');
      await busy('Buổi hướng dẫn trùng phiên đã ghim', local(pinned.startAt), local(pinned.endAt), '2026-12-29');
      await planner();
      const before = await matchState('13-conflict-before');
      const run = await begin('REPLAN');
      await modal.getByText('Phiên đã ghim bị xung đột', { exact: true }).waitFor({ timeout: 65000 });
      const terminal = await get('/planning-runs/' + run.runId);
      check([terminal.status, terminal.replanOutcome, terminal.revisionId], ['FAILED', 'PINNED_CONFLICT', null], 'blocked outcome');
      const after = await matchState('13-conflict-after');
      check([after.activeRevisionId, after.draftRevisionId], [before.activeRevisionId, null], 'conflict pointers');
      check(checkpoints['13-conflict-after'].db, checkpoints['13-conflict-before'].db, 'conflict preserves persisted state');
      await picture('13-pinned-conflict');
    });
    await step('Discard', async () => {
      await goto('/availability');
      await page.getByText('Buổi hướng dẫn trùng phiên đã ghim', { exact: true }).first().click();
      const detail = page.locator('.availability-detail');
      await detail.getByRole('button', { name: /Xóa/ }).click();
      const confirmation = page.locator('.availability-delete');
      await action('/availability/blocks/' + dbSnapshot().busy.at(-1)[0], 'DELETE',
        () => confirmation.getByRole('button', { name: /Xóa/ }).click());
      await confirmation.waitFor({ state: 'hidden' });
      await goto('/profile');
      await page.getByLabel('Khung giờ học ưa thích').selectOption('EVENING');
      await action('/profile', 'PATCH', () => button('Lưu thay đổi').click());
      await planner();
      const draft = await draftFor(await begin('REPLAN'), '14-discard-draft');
      const before = await matchState('14-discard-before');
      await action('/discard', 'POST', () => button('Hủy bản nháp').click(), 204);
      await draftGrid.waitFor({ state: 'hidden' });
      await page.reload();
      await activeUi.waitFor();
      const after = await matchState('14-discard-after');
      check([after.activeRevisionId, after.draftRevisionId], [before.activeRevisionId, null], 'discard pointers');
      check(dbSnapshot().revisions.find(row => row[0] === draft.revisionId)[1], 'DISCARDED', 'discard persisted');
      check(checkpoints['14-discard-after'].allocations[after.activeRevisionId],
        checkpoints['14-discard-before'].allocations[before.activeRevisionId], 'discard leaves active allocations');
      const beforeDb = checkpoints['14-discard-before'].db;
      const afterDb = checkpoints['14-discard-after'].db;
      for (const key of ['busy', 'courses', 'tasks', 'progress']) {
        check(afterDb[key], beforeDb[key], 'discard leaves ' + key);
      }
      const [preference, inputVersion, ledgerVersion] = beforeDb.profiles[0];
      check(afterDb.profiles, [[preference, inputVersion + 1, ledgerVersion]], 'discard bumps only input version');
      check(mutations.filter(row => row[2].endsWith('/apply')).length, 2, 'exactly two explicit applies');
      check(networkErrors, [], 'browser runtime errors');
      await picture('14-discarded');
    });
    await step('Busy blocks owner isolation', async () => {
      const otherContext = await localContext();
      try {
        const other = await otherContext.newPage();
        await registerAndLogin(other, 'w11_simulated_other_student');
        await other.goto(origin + '/profile');
        await other.getByLabel('Họ và tên').fill('Nguyễn Bình An (mô phỏng)');
        await button('Lưu thay đổi', other).click();
        await other.getByText('Đã lưu hồ sơ học tập').waitFor();
        const response = other.waitForResponse(res => new URL(res.url()).pathname === '/api/v1/availability/blocks');
        await other.goto(origin + '/calendar');
        const blocks = await readResponse(await response, 'second owner browser', '/api/v1/availability/blocks', 'GET');
        check([blocks.status, blocks.data], [200, []], 'other owner receives no busy blocks');
        await other.getByRole('region', { name: 'Lịch học 7 ngày' }).waitFor();
        check(await busyBlocks(other).count(), 0, 'other owner sees no busy blocks');
        await other.screenshot({ path: evidence('15-other-owner-calendar.png'), fullPage: true });
        await goto('/calendar');
        await assertBusyBlocks([...recurringBusy, oneOffBusy]);
      } finally {
        await otherContext.close();
      }
    });
    if (Object.values(report).some(result => result.status === 'FAIL')) process.exitCode = 1;
  } catch (error) {
    const location = new URL(page.url()).pathname;
    const heading = await page.getByRole('heading').allTextContents().catch(() => []);
    write('failure-location.json', { location, heading, networkErrors });
    if (current) await picture('failure').catch(() => {});
    throw error;
  } finally {
    if (process.env.W11_BROWSER_NFR !== '1') {
      if (!fallbackDemo) write('report.json', report);
      write('api.json', apiCapture);
      write('oracle.json', oracle);
      write('mysql.json', checkpoints);
      write('browser-writes.json', mutations);
    }
    await browser.close();
  }
}

main().catch(error => {
  console.error(error.message);
  process.exitCode = 1;
});
