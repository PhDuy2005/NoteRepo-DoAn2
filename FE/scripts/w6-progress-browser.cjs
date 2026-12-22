const assert = require('node:assert/strict');
const http = require('node:http');
const fs = require('node:fs/promises');
const path = require('node:path');
const { chromium } = require('playwright-core');

const createdAt = '2026-12-22T00:00:00Z';
const user = { id: 1, username: 'lan_pham_simulated', enabled: true, roles: ['ROLE_USER'], createdAt, updatedAt: createdAt };
const profile = {
  fullName: 'Phạm Ngọc Lan (mô phỏng)', studentCode: null, major: null, notes: null,
  timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 240,
  preferredPeriod: 'ANY', inputVersion: 1, createdAt, updatedAt: createdAt,
};
const course = { id: 1, name: 'Thiết kế tương tác', code: 'TK01', color: '#4765BC', instructor: null, archivedAt: null };
const task = { id: 1, courseId: 1, title: 'Phác thảo giao diện thư viện', type: 'PROJECT',
  deadlineAt: '2026-12-31T09:00:00Z', estimatedMinutes: 60, remainingMinutes: 60, importance: 2,
  status: 'PENDING', completedAt: null, archivedAt: null };
const fixture = () => ({ streams: [], requests: [], latest: null, draftRevisionId: null });
let state;

function json(response, data, status = 200) {
  response.writeHead(status, { 'Content-Type': 'application/json', 'X-Input-Version': '1' });
  response.end(JSON.stringify({ statusCode: status, data, message: 'Fixture', error: null }));
}
const streamFrame = run => `event:status\ndata:${JSON.stringify(run)}\n\n`;
const backend = http.createServer(async (request, response) => {
  const url = new URL(request.url, 'http://localhost');
  const route = url.pathname.replace(/^\/api\/v1/, '');
  state.requests.push(`${request.method} ${route}`);
  if (route === '/auth/login') return json(response, {
    user, tokenType: 'Bearer', expiresIn: 3600, accessToken: 'synthetic-browser-fixture', sessionId: 'synthetic-visual-test',
  });
  if (route === '/auth/account') return json(response, user);
  if (route === '/profile') return json(response, profile);
  if (route === '/courses' || route === '/tasks') {
    const items = url.searchParams.get('archived') === 'true' ? [] : [route === '/courses' ? course : task];
    return json(response, { items, page: 0, size: 100, totalElements: items.length, totalPages: items.length });
  }
  if (/^\/weeks\//.test(route)) return json(response, { planId: 1, weekStart: route.split('/')[2], activeRevisionId: 6, draftRevisionId: state.draftRevisionId });
  if (/^\/plans\/1\/revisions\/[67]$/.test(route)) {
    const id = +route.at(-1);
    const weekStart = state.latest?.weekStart ?? new Date('2026-12-21').toISOString().slice(0, 10);
    return json(response, {
      planId: 1, revisionId: id, revisionNo: id, state: id === 6 ? 'ACTIVE' : 'DRAFT', source: 'GENERATE',
      baseActiveRevisionId: id === 6 ? null : 6, inputVersion: 1, stale: false, weekStart,
      summary: { provenance: 'MULTI_AGENT', executionOutcome: 'SUCCESS' },
      sessions: [{ allocationId: id, logicalSessionId: id, taskId: 1, startAt: `${weekStart}T08:00:00Z`,
        endAt: `${weekStart}T09:00:00Z`, pinned: false, source: 'GENERATE' }],
      warnings: [], diff: { added: [7], removed: [], moved: [], unchanged: [] },
    });
  }
  if (route === '/planning-runs' && request.method === 'POST') {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const { weekStart } = JSON.parse(Buffer.concat(chunks).toString());
    state.latest = { runId: 9, weekStart, status: 'QUEUED', revisionId: null, errorCode: null };
    return json(response, state.latest, 202);
  }
  if (route === '/planning-runs/9') return json(response, state.latest);
  if (route === '/planning-runs/9/events') {
    response.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-cache' });
    response.flushHeaders();
    state.streams.push(response);
    response.write(state.streams.length === 2 ? ': heartbeat\n\n' : streamFrame(state.latest));
    return;
  }
  return json(response, null, 404);
});

const status = (phase, seq, completed, activeRoles = []) => ({
  ...state.latest, status: 'RUNNING', progress: { seq, phase, completed, activeRoles,
    activity: activeRoles.includes('PLANNER') ? 'REFINE' : null, fallback: false },
});
function emit(snapshot) {
  state.latest = snapshot;
  state.streams.at(-1).write(streamFrame(snapshot));
}

async function scenario(browser, ui, width, out) {
  state = fixture();
  const context = await browser.newContext({ viewport: { width, height: 900 }, reducedMotion: 'reduce', hasTouch: width < 500 });
  const page = await context.newPage();
  await page.clock.setFixedTime(new Date(createdAt));
  page.setDefaultTimeout(9000);
  const pageErrors = [];
  page.on('pageerror', error => pageErrors.push(error.message));
  const picture = name => page.screenshot({ path: path.join(out, `${width}-${name}.png`) });
  const modal = page.locator('.run-progress');
  const opener = page.getByRole('button', { name: 'Xem tiến trình', exact: true });
  const close = modal.getByRole('button', { name: 'Đóng', exact: true });
  const currentStep = phase => modal.locator('[aria-current="step"]').getByText(phase, { exact: true });
  try {
    await page.goto(`${ui}/planner`);
    await page.getByLabel('Tên đăng nhập').fill(user.username);
    await page.getByLabel('Mật khẩu').fill('unused-fixture-password');
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await page.waitForURL('**/planner');
    const background = page.getByRole('heading', { name: 'Kế hoạch đang áp dụng' });
    await background.waitFor();
    const generate = page.locator('.sf-planner__config').getByRole('button', { name: 'Tạo bản nháp' });
    await generate.click();
    await modal.getByText('Đang chờ hệ thống bắt đầu').waitFor();
    const building = status('BUILD', 3, ['PREPARE'], ['PLANNER', 'CRITIC']);
    emit(building);
    await currentStep('Xây dựng phương án').waitFor();
    await modal.getByText('Lập lịch', { exact: true }).waitFor();
    await modal.getByText('Rà soát', { exact: true }).waitFor();
    assert.equal(await modal.getAttribute('aria-modal'), 'true');
    assert.equal(await page.locator('#app').getAttribute('inert'), '');
    assert.equal(await page.locator('.sf-planner__config select').evaluate(select => {
      select.focus();
      return document.activeElement === select;
    }), false, 'background select cannot receive focus while the modal opens');
    await page.keyboard.press('Tab');
    assert.equal(await close.evaluate(el => document.activeElement === el), true);
    await page.keyboard.press('Shift+Tab');
    assert.equal(await close.evaluate(el => document.activeElement === el), true);
    const layout = await modal.evaluate(el => {
      const box = el.getBoundingClientRect();
      return { left: box.left, right: box.right, width: box.width, inlineOverflow: el.scrollWidth - el.clientWidth,
        pageOverflow: document.documentElement.scrollWidth - innerWidth };
    });
    assert.ok(layout.left >= 0 && layout.right <= width);
    assert.equal(layout.inlineOverflow, 0);
    assert.equal(layout.pageOverflow, 0);
    await picture('open');

    await page.keyboard.press('Escape');
    await modal.waitFor({ state: 'hidden' });
    await page.waitForFunction(() => document.activeElement?.textContent?.trim() === 'Xem tiến trình');
    await background.waitFor();
    const checking = status('CHECK', 5, ['PREPARE', 'BUILD']);
    emit(checking);
    await page.locator('.sf-planner__progress').getByText('Kiểm tra kết quả', { exact: false }).waitFor();
    await picture('closed');
    await page.keyboard.press('Enter');
    await currentStep('Kiểm tra kết quả').waitFor();
    assert.equal(state.streams.length, 1);
    assert.equal(state.requests.filter(r => r === 'POST /planning-runs').length, 1);
    const reconnectResponse = page.waitForResponse(r => /\/planning-runs\/9\/events$/.test(r.url()));
    state.streams.at(-1).end();
    await modal.getByText('Đang kết nối lại', { exact: false }).waitFor();
    await reconnectResponse;
    await picture('reconnecting');
    await close.click();
    await modal.waitFor({ state: 'hidden' });

    const restoredResponse = page.waitForResponse(r => /\/planning-runs\/9\/events$/.test(r.url()));
    await page.reload();
    await opener.waitFor();
    assert.equal(await modal.count(), 0);
    await opener.click();
    await currentStep('Kiểm tra kết quả').waitFor();
    await page.mouse.click(3, 3);
    await modal.waitFor({ state: 'hidden' });
    await restoredResponse;
    assert.equal(state.streams.length, 3);
    state.draftRevisionId = 7;
    emit({ ...checking, status: 'SUCCEEDED', revisionId: 7,
      progress: { ...checking.progress, seq: 6, phase: 'SAVE', completed: ['PREPARE', 'BUILD', 'CHECK', 'SAVE'] } });
    state.streams.at(-1).end();
    const viewDraft = page.getByRole('button', { name: 'Xem bản nháp', exact: true });
    await viewDraft.waitFor();
    assert.equal(await modal.count(), 0);
    await opener.click();
    await modal.getByText('Bản nháp đã sẵn sàng').waitFor();
    await picture('ready');
    await modal.getByRole('button', { name: 'Xem bản nháp', exact: true }).click();
    await modal.waitFor({ state: 'hidden' });
    await page.waitForFunction(() => document.activeElement?.textContent?.includes('Các phiên đề xuất'));
    assert.equal(state.requests.filter(r => r === 'POST /planning-runs').length, 1);
    assert.equal(state.requests.filter(r => /apply$/.test(r)).length, 0);
    assert.equal(new URL(page.url()).pathname, '/planner');
    assert.equal(await page.evaluate(() => matchMedia('(prefers-reduced-motion: reduce)').matches), true);
    const requests = state.requests.filter(r => r.includes('planning-runs'));

    state = fixture();
    await generate.click();
    await modal.getByText('Đang chờ hệ thống bắt đầu').waitFor();
    await close.click();
    await modal.waitFor({ state: 'hidden' });
    emit({ ...state.latest, status: 'FAILED', errorCode: 'FIXTURE_FAILURE' });
    state.streams.at(-1).end();
    await page.locator('.sf-planner__progress').getByText('Chưa tạo được bản nháp', { exact: false }).waitFor();
    assert.equal(await modal.count(), 0);
    await opener.click();
    await modal.getByRole('button', { name: 'Tạo lịch lại' }).waitFor();
    assert.ok(!(await modal.innerText()).includes('FIXTURE_FAILURE'));
    assert.equal(state.requests.filter(r => r === 'POST /planning-runs').length, 1);
    await picture('failed');
    assert.deepEqual(pageErrors, []);
    return { viewport: `${width}x900`, layout, requests,
      reducedMotion: true, touchEmulated: width < 500, failedWhileClosed: 'PASS', assistiveTechnologySpeech: 'NOT RUN' };
  } catch (error) {
    await picture('failure');
    console.error('Visible text:', (await page.locator('body').innerText()).slice(0, 1500));
    console.error('Requests:', state.requests, 'pageErrors:', pageErrors);
    throw error;
  } finally {
    await context.close();
  }
}

async function main() {
  const frontend = path.join(__dirname, '..');
  const out = path.join(frontend, '.tmp', 'w6-progress-browser-evidence');
  await fs.mkdir(out, { recursive: true });
  await new Promise(resolve => backend.listen(0, '127.0.0.1', resolve));
  let vite;
  let browser;
  try {
    process.env.W6_API_PROXY_TARGET = `http://127.0.0.1:${backend.address().port}`;
    process.env.VITE_STUDYFLOW_MODE = 'api';
    const { createServer } = await import('vite');
    vite = await createServer({ root: frontend, server: { host: '127.0.0.1', port: 0 } });
    await vite.listen();
    const ui = `http://127.0.0.1:${vite.httpServer.address().port}`;
    browser = await chromium.launch({
      ...(process.env.W2_TEST_CHROME ? { executablePath: process.env.W2_TEST_CHROME } : {}),
    });
    const results = [];
    for (const width of [360, 1440]) {
      results.push(await scenario(browser, ui, width, out));
      await fs.writeFile(path.join(out, 'report.json'), JSON.stringify(results, null, 2));
    }
    console.log(JSON.stringify({ browser: browser.version(), route: '/planner', out, results }, null, 2));
  } finally {
    await browser?.close();
    await vite?.close();
    backend.closeAllConnections();
    backend.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
