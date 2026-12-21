const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const { chromium } = require('playwright-core');

const ui = process.env.W6_SSE_FIXTURE_UI || 'http://127.0.0.1:5186';
const api = process.env.W6_SSE_FIXTURE_API || ui;
assert.match(ui, /^http:\/\/127\.0\.0\.1:(5186)$/);
assert.match(api, /^http:\/\/127\.0\.0\.1:(5186|18184)$/);
const username = 'w6browser_' + crypto.randomBytes(6).toString('hex');
const password = crypto.randomBytes(24).toString('base64url');
const key = () => ({ 'Idempotency-Key': crypto.randomUUID() });

async function request(path, expected, body, extraHeaders = {}) {
  const response = await fetch(`${api}/api/v1${path}`, {
    method: body === undefined ? 'GET' : 'POST',
    headers: { 'Content-Type': 'application/json', ...extraHeaders },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  assert.equal(response.status, expected, path);
  return { data: (await response.json()).data, headers: response.headers };
}

async function main() {
  await request('/auth/register', 201, { username, password, confirmPassword: password });
  const { data: login } = await request('/auth/login', 200, { username, password });
  const auth = { Authorization: `Bearer ${login.accessToken}` };
  await request('/profile', 201, { fullName: 'Mai Nguyen Simulated SSE' }, { ...auth, ...key() });
  const { data: course } = await request('/courses', 201, {
    name: 'Simulated SSE Planning Studio', color: '#4765BC',
  }, { ...auth, ...key() });
  const { headers: profileHeaders } = await request('/profile', 200, undefined, auth);
  const planTime = new Date(Date.now() + 7 * 3_600_000);
  const daysToNextMonday = 7 - ((planTime.getUTCDay() + 6) % 7);
  planTime.setUTCDate(planTime.getUTCDate() + daysToNextMonday);
  const nextMonday = planTime.toISOString().slice(0, 10);
  planTime.setUTCDate(planTime.getUTCDate() + 4);
  const deadlineAt = `${planTime.toISOString().slice(0, 10)}T22:00:00+07:00`;
  await request('/tasks', 201, {
    courseId: course.id, title: 'Simulated SSE study task',
    type: 'OTHER', deadlineAt, estimatedMinutes: 60, importance: 2.0,
  }, { ...auth, ...key(), 'If-Match': `"input-${profileHeaders.get('X-Input-Version')}"` });

  const browser = await chromium.launch({
    headless: true,
    ...(process.env.W64_BROWSER_PATH ? { executablePath: process.env.W64_BROWSER_PATH } : {}),
  });
  try {
    const page = await browser.newPage({ viewport: { width: 1366, height: 900 } });
    page.on('pageerror', error => console.error('Browser error:', error.message));
    page.on('response', response => {
      if (response.status() >= 400) console.error('Response:', response.status(), new URL(response.url()).pathname);
    });
    const runRequests = [];
    page.on('request', req => {
      const path = new URL(req.url()).pathname;
      if (path.startsWith('/api/v1/planning-runs')) runRequests.push([req.method(), path]);
    });
    await page.goto(`${ui}/planner`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.getByLabel('Tên đăng nhập').fill(username);
    await page.getByLabel('Mật khẩu').fill(password);
    await page.getByRole('button', { name: 'Đăng nhập' }).click();
    await page.waitForURL('**/planner');
    const week = page.locator('.sf-planner__config select');
    try {
      await week.selectOption({ index: 1, timeout: 10_000 });
    } catch (error) {
      console.error('Planner screen:', new URL(page.url()).pathname, (await page.locator('body').innerText()).slice(0, 700));
      throw error;
    }
    const empty = page.getByText('Chưa có bản nháp kế hoạch tuần', { exact: true });
    await empty.waitFor();
    const eventResponse = page.waitForResponse(res => /\/planning-runs\/\d+\/events$/.test(res.url()));
    await page.getByRole('button', { name: 'Tạo bản nháp', exact: true }).first().click();
    const stream = await eventResponse;
    assert.equal(stream.status(), 200);
    assert.match(stream.headers()['content-type'], /^text\/event-stream/);
    const eventPath = new URL(stream.url()).pathname;
    const runPath = eventPath.replace(/^\/api\/v1/, '').replace(/\/events$/, '');
    let beforeReload;
    for (let attempt = 0; attempt < 100; attempt++) {
      beforeReload = await request(runPath, 200, undefined, auth);
      if (beforeReload.data.status !== 'QUEUED') break;
      await new Promise(resolve => setTimeout(resolve, 100));
    }
    assert.equal(beforeReload.data.status, 'RUNNING', 'Provider delay must keep the run active before reload');
    await page.reload({ waitUntil: 'domcontentloaded' });
    await page.locator('.sf-planner__config select').selectOption({ index: 1 });
    await page.locator('.sf-planner__review-grid').waitFor({ timeout: 70_000 });
    await page.locator('.sf-planner__config select').selectOption({ index: 0 });
    await page.getByText('Chưa có bản nháp kế hoạch tuần', { exact: true }).waitFor();
    await page.locator('.sf-planner__config select').selectOption({ index: 1 });
    await page.locator('.sf-planner__review-grid').waitFor({ timeout: 10000 });
    const { data: draftWeek } = await request(`/weeks/${nextMonday}/plan`, 200, undefined, auth);
    assert.ok(draftWeek.draftRevisionId);
    assert.equal(draftWeek.activeRevisionId, null);
    assert.equal(runRequests.filter(([method]) => method === 'POST').length, 1);
    assert.ok(runRequests.filter(([method, path]) => method === 'GET' && path === eventPath).length >= 2);
    await page.getByRole('button', { name: 'Áp dụng', exact: true }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Áp dụng kế hoạch' }).click();
    await page.getByRole('heading', { name: 'Kế hoạch đang áp dụng' }).waitFor();
    const { data: activeWeek } = await request(`/weeks/${nextMonday}/plan`, 200, undefined, auth);
    assert.equal(activeWeek.activeRevisionId, draftWeek.draftRevisionId);
    assert.equal(activeWeek.draftRevisionId, null);
    await page.reload();
    await page.locator('.sf-planner__config select').selectOption({ index: 1 });
    await page.getByRole('heading', { name: 'Kế hoạch đang áp dụng' }).waitFor();
    const otherUsername = 'w64other_' + crypto.randomBytes(6).toString('hex');
    const otherPassword = crypto.randomBytes(24).toString('base64url');
    await request('/auth/register', 201, { username: otherUsername, password: otherPassword, confirmPassword: otherPassword });
    const { data: otherLogin } = await request('/auth/login', 200, { username: otherUsername, password: otherPassword });
    await request('/profile', 201, { fullName: 'Simulated second learner' },
      { Authorization: `Bearer ${otherLogin.accessToken}`, ...key() });
    await page.getByRole('button', { name: 'Đăng xuất' }).click();
    await page.waitForURL('**/login');
    await page.getByLabel('Tên đăng nhập').fill(otherUsername);
    await page.getByLabel('Mật khẩu').fill(otherPassword);
    await page.getByRole('button', { name: 'Đăng nhập' }).click();
    await page.waitForURL('**/dashboard');
    await page.goto(`${ui}/planner`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    try {
      await page.getByText('Chưa có bản nháp kế hoạch tuần', { exact: true }).waitFor({ timeout: 10000 });
    } catch (error) {
      console.error('Second account screen:', (await page.locator('body').innerText()).slice(0, 1000));
      throw error;
    }
    console.log(JSON.stringify({
      scenario: 'fresh synthetic planner Generate → SSE → Apply → reload',
      route: '/planner',
      viewport: '1366x900',
      week: nextMonday,
      runRequests,
      streamStatus: stream.status(),
      mediaType: stream.headers()['content-type'],
      statusBeforeReload: beforeReload.data.status,
      sameSessionAccountSwitch: true,
      draftRevisionId: draftWeek.draftRevisionId,
      persistedActiveRevisionId: activeWeek.activeRevisionId,
    }, null, 2));
  } finally {
    await browser.close();
  }
}

main().catch(error => {
  console.error(error.stack);
  process.exitCode = 1;
});
