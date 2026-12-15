// Run with a live frontend and API, and playwright-core available on NODE_PATH.
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { after, before, test } = require('node:test');
const { chromium } = require('playwright-core');

const ui = process.env.W2_TEST_UI || 'http://127.0.0.1:15173';
const api = process.env.W2_TEST_API || 'http://127.0.0.1:18781/api/v1';
const blocksUrl = '**/availability/blocks**';
const testScope = randomUUID().slice(0, 8);
let browser;

before(async () => {
  browser = await chromium.launch({ executablePath: process.env.W2_TEST_CHROME });
  console.log('W2 fixture run ' + testScope);
});
after(async () => { await browser?.close(); });

async function request(path, { method = 'GET', token, body, key, version, status = 200 } = {}) {
  const response = await fetch(api + path, {
    method,
    headers: {
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(key ? { 'Idempotency-Key': key } : {}),
      ...(version ? { 'If-Match': version } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  assert.equal(response.status, status, method + ' ' + path);
  return response;
}

async function readEnvelope(response) {
  const envelope = await response.json();
  assert.equal(typeof envelope.statusCode, 'number', 'response must use RestResponse envelope');
  const status = typeof response.status === 'function' ? response.status() : response.status;
  assert.equal(envelope.statusCode, status, 'RestResponse statusCode must match HTTP status');
  assert.ok(Object.hasOwn(envelope, 'data'), 'RestResponse must include data');
  const ok = typeof response.ok === 'function' ? response.ok() : response.ok;
  if (ok) assert.equal(envelope.error, null, 'successful response must not contain error');
  else assert.ok(envelope.error, 'failed response must contain error details');
  return envelope;
}

async function account(suffix) {
  const username = 'w2_' + testScope + '_' + suffix;
  const password = 'W2!' + randomUUID();
  await request('/auth/register', { method: 'POST', body: { username, password, confirmPassword: password }, status: 201 });
  const login = await request('/auth/login', { method: 'POST', body: { username, password } });
  const token = (await readEnvelope(login)).data.accessToken;
  const body = { fullName: 'Nguyễn Minh An (mô phỏng)' };
  const key = randomUUID();
  await request('/profile', { method: 'POST', token, body, key, status: 201 });
  return { token, username, password, profileCommand: { body, key } };
}

async function open(t, user, options = {}) {
  const context = await browser.newContext(options);
  t.after(() => context.close());
  const page = await context.newPage();
  page.setDefaultTimeout(8000);
  await page.addInitScript(token => localStorage.setItem('edumate_access_token', token), user.token);
  await page.goto(ui + '/availability', { waitUntil: 'commit' });
  try {
    await page.locator('.avail-calendar').waitFor();
  } catch (error) {
    throw new Error('Could not open availability at ' + new URL(page.url()).pathname + '. ' +
      (await page.getByRole('alert').allTextContents()).join(' '), { cause: error });
  }
  return page;
}

function retry(page) { return page.getByRole('button', { name: 'Thử lại thao tác đã gửi' }); }
function form(page) { return page.locator('.availability-drawer form'); }
function block(page, title) { return page.locator('.avail-busy').filter({ hasText: title }); }
function week(page) { return page.locator('[data-week-start]').getAttribute('data-week-start'); }
async function openForm(page) {
  await page.getByRole('button', { name: /Thêm khung bận/ }).click();
  await form(page).waitFor();
}

async function editBlock(page, title) {
  await block(page, title).click();
  await page.getByRole('dialog').getByRole('button', { name: /Sửa|Chỉnh sửa/ }).click();
}
function readBlocks(token, weekStart) {
  return request('/availability/blocks?weekStart=' + weekStart, { token });
}

async function submit(page, title, start = '09:00', end = '10:00') {
  await openForm(page);
  await form(page).getByLabel('Tên hoạt động').fill(title);
  await form(page).getByRole('textbox', { name: /^Bắt đầu/ }).fill(start);
  await form(page).getByRole('textbox', { name: /^Kết thúc/ }).fill(end);
  await form(page).getByRole('button', { name: 'Thêm khung bận', exact: true }).click();
}

function command(request) {
  const headers = request.headers();
  return {
    method: request.method(), url: request.url(), body: request.postData(),
    key: headers['idempotency-key'], version: headers['if-match'],
  };
}

test('R01/R03/R04/R13 · replay committed POST, PATCH and DELETE after response loss', async t => {
  const user = await account('replay');
  const page = await open(t, user);
  const weekStart = await week(page);
  const initial = await readBlocks(user.token, weekStart);
  assert.equal(initial.headers.get('x-input-version'), '0');
  let title = 'W2 replay ' + testScope;

  for (const [index, method] of ['POST', 'PATCH', 'DELETE'].entries()) {
    const attempts = [];
    const statuses = [];
    const intercept = async route => {
      if (route.request().method() !== method) return route.continue();
      attempts.push(command(route.request()));
      const response = await route.fetch();
      statuses.push(response.status());
      if (attempts.length === 1) return route.abort('failed');
      await route.fulfill({ response });
    };
    await page.route(blocksUrl, intercept);
    if (method === 'POST') await submit(page, title);
    if (method === 'PATCH') {
      await editBlock(page, title);
      title += ' revised';
      await form(page).getByLabel('Tên hoạt động').fill(title);
      await form(page).getByRole('button', { name: 'Lưu thay đổi' }).click();
    }
    if (method === 'DELETE') {
      await block(page, title).click();
      await page.getByRole('dialog').getByRole('button', { name: /Xóa/ }).click();
      await page.getByRole('alertdialog').getByRole('button', { name: /Xóa/ }).click();
    }
    await retry(page).waitFor();
    if (method === 'POST') {
      await page.getByRole('button', { name: 'Thử tải lại lịch' }).click();
      await block(page, title).waitFor();
      await page.locator('a[href="/profile"]').click();
      await page.getByLabel('Giờ đi ngủ').waitFor();
      await page.locator('a[href="/availability"]').click();
      await retry(page).waitFor();
      assert.equal(await page.getByRole('button', { name: 'Tuần sau' }).isDisabled(), true);
    }
    await retry(page).click({ trial: true });
    const replayed = page.waitForResponse(response => response.url().includes('/availability/blocks') && response.request().method() === method);
    await retry(page).evaluate(button => { button.click(); button.click(); });
    await replayed;
    await retry(page).waitFor({ state: 'detached' });
    await page.locator('.avail-calendar').waitFor();
    await page.unroute(blocksUrl, intercept);
    const status = [201, 200, 204][index];
    assert.deepEqual(statuses, [status, status]);
    assert.equal(attempts.length, 2);
    assert.ok(attempts[0].key);
    assert.deepEqual(attempts[0], attempts[1]);
    const persisted = await readBlocks(user.token, weekStart);
    assert.equal(persisted.headers.get('x-input-version'), String(index + 1));
    assert.deepEqual((await readEnvelope(persisted)).data.map(item => item.title), method === 'DELETE' ? [] : [title]);
  }
});

test('R05 · real BUSY_CONFLICT on retry requires explicit confirmation with a new key', async t => {
  const user = await account('conflict');
  const page = await open(t, user);
  const weekStart = await week(page);
  await submit(page, 'Existing meeting');
  await block(page, 'Existing meeting').waitFor();
  const attempts = [];
  const replies = [];
  await page.route(blocksUrl, async route => {
    if (route.request().method() !== 'POST') return route.continue();
    attempts.push(command(route.request()));
    const response = await route.fetch();
    replies.push({ status: response.status(), data: await readEnvelope(response) });
    if (attempts.length === 1) return route.abort('failed');
    await route.fulfill({ response });
  });
  await submit(page, 'Conflict from retry');
  await retry(page).waitFor();
  await retry(page).click();
  const dialog = page.getByRole('dialog', { name: 'Khung giờ bị trùng' });
  await dialog.waitFor();
  assert.match(await dialog.locator('li').innerText(), /09:00–10:00/);
  assert.deepEqual(replies.map(reply => reply.status), [409, 409]);
  assert.equal(replies[1].data.error.code, 'BUSY_CONFLICT');
  assert.deepEqual(attempts[0], attempts[1]);
  assert.equal((await readBlocks(user.token, weekStart)).headers.get('x-input-version'), '1');
  await dialog.getByRole('button', { name: 'Xác nhận giữ cả hai' }).click();
  await block(page, 'Conflict from retry').waitFor();
  const left = await block(page, 'Existing meeting').boundingBox();
  const right = await block(page, 'Conflict from retry').boundingBox();
  assert.ok(left.x + left.width <= right.x || right.x + right.width <= left.x);
  const busySummary = page.locator('.availability-summary article').filter({ hasText: 'Thời gian bận' });
  assert.equal(await busySummary.locator('strong').innerText(), '1 giờ');
  assert.deepEqual(replies.map(reply => reply.status), [409, 409, 201]);
  assert.notEqual(attempts[2].key, attempts[1].key);
  assert.equal(JSON.parse(attempts[2].body).confirmationFingerprint, replies[1].data.error.details.confirmationFingerprint);
  assert.equal((await readBlocks(user.token, weekStart)).headers.get('x-input-version'), '2');
});

test('R02/R08/R09 · fail a reload and a replay, then recover a committed write with read-only reload', async t => {
  const user = await account('refresh');
  const page = await open(t, user);
  const weekStart = await week(page);
  let failReads = false;
  const attempts = [];
  const persistedStatuses = [];
  await page.route(blocksUrl, async route => {
    if (route.request().method() === 'GET') {
      return failReads ? route.abort('failed') : route.continue();
    }
    attempts.push(command(route.request()));
    if (attempts.length === 2) return route.abort('failed');
    const response = await route.fetch();
    persistedStatuses.push(response.status());
    if (attempts.length === 1) return route.abort('failed');
    await route.fulfill({ response });
  });
  await submit(page, 'Refresh recovery');
  await retry(page).waitFor();
  failReads = true;
  const failedRead = page.waitForEvent('requestfailed', { predicate: req => req.method() === 'GET' && req.url().includes('/availability/blocks') });
  await page.getByRole('button', { name: 'Thử tải lại lịch' }).click();
  await failedRead;
  await retry(page).click();
  await retry(page).click();
  await page.getByText(/Đã lưu thay đổi.*chưa tải lại được lịch/).waitFor();
  assert.equal(await retry(page).count(), 0);
  assert.equal(attempts.length, 3);
  assert.deepEqual(attempts, [attempts[0], attempts[0], attempts[0]]);
  assert.deepEqual(persistedStatuses, [201, 201]);
  failReads = false;
  await page.getByRole('button', { name: 'Thử tải lại lịch' }).click();
  await block(page, 'Refresh recovery').waitFor();
  assert.equal(attempts.length, 3);
  assert.equal((await readBlocks(user.token, weekStart)).headers.get('x-input-version'), '1');
});

test('R10/R11 · Quick Mark revision preserves 00:00–24:00 and an existing edit draft', async t => {
  const user = await account('quick');
  const page = await open(t, user);
  const weekStart = await week(page);
  await submit(page, 'Existing editable block');
  await editBlock(page, 'Existing editable block');
  await form(page).getByLabel('Tên hoạt động').fill('Unsaved edit');
  await page.keyboard.press('Escape');
  await page.locator('.day-menu-trigger').first().click();
  await page.getByText(/bận cả ngày/i).first().click();
  const dialog = page.getByRole('dialog', { name: 'Khung giờ bị trùng' });
  await dialog.getByRole('button', { name: 'Sửa lại' }).click();
  await form(page).getByRole('button', { name: 'Thêm khung bận', exact: true }).waitFor();
  assert.equal(await form(page).getByLabel('Tên hoạt động').inputValue(), 'Bận cả ngày');
  assert.equal(await form(page).locator('input[value=ONE_OFF]').isChecked(), true);
  assert.equal(await form(page).locator('input[type="date"]').inputValue(), weekStart);
  assert.equal(await form(page).getByRole('textbox', { name: /^Bắt đầu/ }).inputValue(), '00:00');
  assert.equal(await form(page).getByRole('textbox', { name: /^Kết thúc/ }).inputValue(), '24:00');
  await page.getByRole('button', { name: 'Khôi phục bản nháp trước' }).click();
  assert.equal(await form(page).getByLabel('Tên hoạt động').inputValue(), 'Unsaved edit');
  assert.equal(await form(page).getByRole('button', { name: 'Lưu thay đổi' }).count(), 1);
  const persisted = await readBlocks(user.token, weekStart);
  assert.equal(persisted.headers.get('x-input-version'), '1');
  assert.deepEqual((await readEnvelope(persisted)).data.map(item => item.title), ['Existing editable block']);
});

test('R12/W1 · account switch clears pending recovery and the new account can replay its W1 profile receipt', async t => {
  const owner = await account('owner');
  const other = await account('other');
  const page = await open(t, owner);
  await submit(page, 'Owner-only meeting');
  await block(page, 'Owner-only meeting').waitFor();
  const weekStart = await week(page);
  await page.route(blocksUrl, route => route.request().method() === 'POST' ? route.abort('failed') : route.continue());
  await submit(page, 'Pending owner-only draft', '11:00', '12:00');
  await retry(page).waitFor();
  await page.getByRole('button', { name: 'Đăng xuất' }).click();
  await page.getByLabel('Tên đăng nhập').fill(other.username);
  await page.getByLabel('Mật khẩu').fill(other.password);
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  await page.locator('a[href="/availability"]').click();
  await page.locator('.avail-calendar').waitFor();
  assert.equal(await page.locator('.avail-busy').count(), 0);
  assert.equal(await retry(page).count(), 0);
  await openForm(page);
  assert.equal(await form(page).getByLabel('Tên hoạt động').inputValue(), '');
  assert.equal(await form(page).getByLabel('Tên hoạt động').isDisabled(), false);
  await page.keyboard.press('Escape');
  assert.deepEqual((await readEnvelope(await readBlocks(other.token, weekStart))).data, []);
  const replay = await request('/profile', { method: 'POST', token: other.token, ...other.profileCommand, status: 201 });
  assert.equal((await readEnvelope(replay)).data.inputVersion, 0);
  await page.locator('a[href="/profile"]').click();
  await page.getByLabel('Giờ đi ngủ').waitFor();
  assert.equal(await page.getByLabel('Giờ đi ngủ').inputValue(), '23:00');
});

test('Calendar selection, week navigation, list and mobile day view', async t => {
  const page = await open(t, await account('calendar'), { hasTouch: true, viewport: { width: 1366, height: 900 } });
  const monday = await week(page);
  await page.getByRole('button', { name: 'Tuần sau' }).click();
  await page.locator('[data-week-start]:not([data-week-start="' + monday + '"]) .avail-free').first().waitFor();
  await page.getByRole('button', { name: 'Hôm nay' }).click();
  await page.locator('[data-week-start="' + monday + '"] .avail-free').first().waitFor();
  const track = page.locator('.avail-day-track').first();
  await page.waitForFunction(() => document.querySelector('.avail-calendar-scroll')?.scrollTop === 264);
  const box = await track.boundingBox();
  const x = box.x + box.width / 2;
  await page.mouse.move(x, box.y + box.height * 10 / 24);
  await page.mouse.down();
  await page.mouse.move(x, box.y + box.height * 9 / 24, { steps: 12 });
  await page.mouse.up();
  assert.equal(await form(page).getByRole('textbox', { name: /^Bắt đầu/ }).inputValue(), '09:00');
  assert.equal(await form(page).getByRole('textbox', { name: /^Kết thúc/ }).inputValue(), '10:00');
  await form(page).getByLabel('Tên hoạt động').fill('Thực hành CSDL');
  await form(page).getByRole('button', { name: 'Thêm khung bận' }).click();
  await block(page, 'Thực hành CSDL').waitFor();
  const cards = page.locator('.avail-busy, .avail-free, .avail-sleep');
  const borders = await cards.evaluateAll(elements => elements.map(element => {
    const style = getComputedStyle(element);
    return [style.borderTopWidth, style.borderBottomWidth, style.borderTopColor, style.borderBottomColor];
  }));
  for (const [top, bottom, topColor, bottomColor] of borders) {
    assert.ok(parseFloat(top) >= 2 && parseFloat(bottom) >= 2, 'Calendar cards need both horizontal borders');
    assert.ok([topColor, bottomColor].every(color => color !== 'rgba(0, 0, 0, 0)'));
  }
  const dayCards = await track.locator('.avail-free, .avail-busy, .avail-sleep').evaluateAll(elements =>
    elements.map(element => element.getBoundingClientRect()).sort((a, b) => a.top - b.top)
      .map(({ top, bottom }) => ({ top, bottom })));
  assert.ok(dayCards.length >= 5);
  for (let i = 1; i < dayCards.length; i++) {
    assert.ok(dayCards[i].top - dayCards[i - 1].bottom >= 3.9, 'Adjacent cards need a visible gap');
  }
  await page.getByRole('button', { name: 'Danh sách', exact: true }).click();
  await page.locator('.week-list').getByText('Thực hành CSDL', { exact: false }).waitFor();
  await page.getByRole('button', { name: 'Tuần', exact: true }).click();
  await page.setViewportSize({ width: 375, height: 812 });
  await page.locator('.day-picker button').first().click();
  await block(page, 'Thực hành CSDL').waitFor();
  assert.equal(await page.locator('.avail-day-track:visible').count(), 1);
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
  await page.locator('.day-picker button').nth(1).click();
  await page.getByRole('button', { name: 'Hôm nay', exact: true }).click();
  assert.equal(await page.locator('.day-picker .is-today').getAttribute('aria-pressed'), 'true');
  await page.locator('.day-picker button').nth(1).click();
  await page.locator('.avail-free:visible').first().tap();
  await form(page).waitFor();
  const tuesday = new Date(monday + 'T12:00:00Z');
  tuesday.setUTCDate(tuesday.getUTCDate() + 1);
  assert.equal(await form(page).locator('input[type=date]').inputValue(), tuesday.toISOString().slice(0, 10));
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
});
