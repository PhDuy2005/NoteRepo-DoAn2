// Run with an API-mode Vite server and playwright-core on NODE_PATH.
// All API calls are intercepted. This tests browser interactions, not persistence.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { chromium } = require('playwright-core');
const path = require('node:path');
const os = require('node:os');
const { checkLayout } = require('../../.agents/skills/edumate-ui-review/scripts/check-layout.cjs');

test('W4 /tasks with simulated API', async t => {
  const browser = await chromium.launch({ executablePath: process.env.W2_TEST_CHROME });
  t.after(() => browser.close());
  const page = await browser.newPage({ hasTouch: true, viewport: { width: 375, height: 812 } });
  page.setDefaultTimeout(6000);
  const out = process.env.UI_REVIEW_DIR || path.join(os.tmpdir(), 'w4-' + Date.now());
  console.log('Evidence', out);
  const course = { id: 3, name: 'Đại số (mô phỏng)', code: null, color: '#244466', instructor: null, archivedAt: null };
  const user = { id: 7, username: 'w4_simulated', enabled: true, roles: ['USER'], createdAt: '2026-01-01', updatedAt: '2026-01-01' };
  let task;
  let version = 1;
  const list = items => ({ items, page: 0, size: 20, totalPages: items.length, totalElements: items.length });
  await page.addInitScript(() => localStorage.setItem('edumate_access_token', 'simulated'));
  await page.route('**/api/v1/**', async route => {
    const request = route.request();
    const url = new URL(request.url()).pathname.slice('/api/v1'.length);
    const send = (json, status = 200) => route.fulfill({ status, json, headers: {
      'X-Input-Version': String(version), 'Access-Control-Expose-Headers': 'X-Input-Version',
    } });
    if (url === '/auth/account') return send(user);
    if (url === '/courses') return send(list([course]));
    if (url === '/courses/3') return send(course);
    if (request.method() === 'GET') {
      if (url === '/tasks') return send(list(task && !task.archivedAt ? [task] : []));
      if (url === '/tasks/1') return send(task);
      if (url === '/tasks/1/archive-impact') return send({
        taskId: 1, inputVersion: version, blocked: false, confirmationFingerprint: 'abc',
      });
      return send({}, 404);
    }
    const input = request.postDataJSON();
    assert.ok(request.headers()['idempotency-key']);
    assert.equal(request.headers()['if-match'], '"input-' + version + '"');
    version++;
    if (url === '/tasks') {
      task = { ...input, id: 1, remainingMinutes: input.estimatedMinutes, status: 'PENDING', completedAt: null, archivedAt: null };
      return send(task, 201);
    }
    if (url === '/tasks/1') Object.assign(task, input);
    else if (url === '/tasks/1/complete') Object.assign(task, {
      status: 'COMPLETED', completedAt: new Date().toISOString(), remainingMinutes: 0,
    });
    else if (url === '/tasks/1/archive') {
      assert.equal(input.confirmationFingerprint, 'abc');
      task.archivedAt = new Date().toISOString();
    } else return send({}, 404);
    return send(task);
  });
  const button = name => page.getByRole('button', { name, exact: true });
  const layout = async (state, selector, controls) => {
    const rows = await checkLayout(page, selector, path.join(out, state), { controls });
    assert.equal(rows.length, 6);
    assert.ok(rows.every(r => r.innerOverflow === 0), JSON.stringify(rows));
    console.log(state, '6 widths without overflow');
  };
  await page.goto((process.env.W4_TEST_UI || 'http://127.0.0.1:15174') + '/tasks');
  await page.locator('.tasks-page').waitFor();
  assert.equal(new URL(page.url()).pathname, '/tasks');
  const form = page.locator('.task-form');
  if (!(await form.isVisible())) await button('Tạo công việc').first().tap();
  await form.locator('button[type=submit]').tap();
  await form.getByRole('alert').first().waitFor();
  await layout('invalid', '.task-form', '.actions button');
  const title = 'Bài tập ' + 'A'.repeat(140);
  await form.getByLabel(/Tên công việc/).fill(title);
  await form.locator('select').first().selectOption('3');
  await form.locator('select').last().selectOption('PROJECT');
  await form.locator('input[type=datetime-local]').fill('2099-01-01T11:00');
  await form.getByLabel(/Thời gian ước lượng/).fill('1,5');
  await form.getByLabel(/Mức độ quan trọng/).fill('4,7');
  await form.locator('button[type=submit]').tap();
  await button('Chi tiết').waitFor();
  assert.equal(task.estimatedMinutes, 90);
  assert.equal(task.deadlineAt, '2099-01-01T11:00:00+07:00');
  await layout('list', '.tasks-page');
  await button('Chi tiết').tap();
  await button('Sửa').tap();
  await form.getByLabel(/Tên công việc/).fill('Ôn tập mô phỏng');
  await button('Lưu thay đổi').tap();
  await button('Chi tiết').tap();
  assert.equal(task.title, 'Ôn tập mô phỏng');
  const dialog = page.getByRole('dialog');
  for (const name of ['Hoàn thành', 'Lưu trữ']) {
    const trigger = button(name);
    await trigger.focus();
    await page.keyboard.press('Enter');
    await dialog.waitFor();
    await page.keyboard.press('Tab');
    assert.ok(await dialog.evaluate(el => el.contains(document.activeElement)));
    await page.keyboard.press('Escape');
    await dialog.waitFor({ state: 'hidden' });
    await trigger.and(page.locator(':focus')).waitFor();
    assert.equal(task.archivedAt, null);
    if (name === 'Hoàn thành') assert.equal(task.completedAt, null);
    await trigger.tap();
    await dialog.waitFor();
    await layout(name === 'Hoàn thành' ? 'complete' : 'archive', '[role=dialog]', '.sf-dialog__footer button');
    await dialog.getByRole('button', { name, exact: true }).tap();
    await dialog.waitFor({ state: 'hidden' });
    if (name === 'Hoàn thành') {
      await button('Chi tiết').tap();
      assert.equal(task.remainingMinutes, 0);
      await button('Lưu trữ').waitFor();
      assert.equal(await button('Sửa').count(), 0);
    }
  }
  assert.ok(task.archivedAt);
  assert.equal(version, 5);
});
