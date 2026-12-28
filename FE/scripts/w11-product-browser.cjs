const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright-core');
const { arm, finish } = require('./w11-nfr-browser.cjs');

const [id, username, week, now] = process.argv.slice(2);
const { W11_UI: origin, W11_DIR: output, W11_BROWSER_PASSWORD: password } = process.env;
const row = { id, clicked: false, week };
const runs = '/api/v1/planning-runs';
const time = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
});

async function main() {
  assert.match(origin, /^http:\/\/127\.0\.0\.1:\d+$/);
  const browser = await chromium.launch({
    executablePath: process.env.W2_TEST_CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
    headless: true,
  });
  try {
    row.browser = browser.version();
    const context = await browser.newContext({
      viewport: { width: 1366, height: 1000 }, timezoneId: 'Asia/Ho_Chi_Minh', locale: 'vi-VN', reducedMotion: 'reduce',
    });
    await context.route('**/*', route => new URL(route.request().url()).origin === origin
      ? route.continue() : route.abort());
    const page = await context.newPage();
    await page.clock.setFixedTime(new Date(now));
    let authorization;
    const streams = [];
    page.on('request', request => {
      if (new URL(request.url()).pathname.startsWith('/api/v1/')) {
        authorization = request.headers().authorization || authorization;
      }
    });
    page.on('response', response => {
      const pathname = new URL(response.url()).pathname;
      if (pathname.startsWith(runs + '/') && pathname.endsWith('/events')) {
        streams.push({ pathname, status: response.status(), type: response.headers()['content-type'] });
      }
    });
    const button = (name, scope = page) => scope.getByRole('button', { name, exact: true });
    async function read(route) {
      assert.ok(authorization);
      const response = await context.request.get(origin + '/api/v1' + route, { headers: { authorization } });
      assert.equal(response.status(), 200);
      return (await response.json()).data;
    }

    await page.goto(origin + '/login');
    await page.getByLabel('Tên đăng nhập').fill(username);
    await page.getByLabel('Mật khẩu').fill(password);
    const login = page.waitForResponse(response => new URL(response.url()).pathname === '/api/v1/auth/login');
    const [authenticated] = await Promise.all([login, button('Đăng nhập').click()]);
    row.loginStatus = authenticated.status();
    assert.equal(row.loginStatus, 200, 'synthetic login');
    await page.waitForURL(url => url.pathname !== '/login');
    await page.goto(origin + '/planner?week=' + week);
    const generate = button('Tạo bản nháp', page.locator('.sf-planner__config'));
    await arm(generate, 'generate');
    try {
      const accepted = page.waitForResponse(response => new URL(response.url()).pathname === runs
        && response.request().method() === 'POST');
      const [response] = await Promise.all([accepted, generate.click()]);
      row.httpStatus = response.status();
      row.rejected = response.status() !== 202;
      assert.equal(row.httpStatus, 202);
      const { data: receipt } = await response.json();
      row.runId = receipt.runId;
      assert.equal(receipt.weekStart, week);
      await button('Xem bản nháp', page.locator('.run-progress')).click({ timeout: 65_000 });
      await page.waitForFunction(() => window.w11Timing.frames.some(frame => !frame.covered),
        undefined, { timeout: 4000 });
    } finally {
      const probe = await finish(page);
      row.clicked = Number.isFinite(probe?.clickAt);
      row.clickAt = probe?.clickAt;
      row.frames = probe?.frames.map(({ cards, ...frame }) => ({ ...frame, cardCount: cards.length }));
      if (row.runId) {
        row.sse = streams.filter(stream => stream.pathname === runs + '/' + row.runId + '/events');
        const terminal = await read('/planning-runs/' + row.runId);
        row.poll = { runId: terminal.runId, revisionId: terminal.revisionId, status: terminal.status };
        row.terminalWithoutDraft = ['FAILED', 'STALE', 'SUCCEEDED'].includes(terminal.status) && !terminal.revisionId;
      }
      const frame = probe?.frames.find(item => !item.covered);
      if (frame) {
        row.renderMs = frame.at - row.clickAt;
        row.revisionId = frame.revisionId;
        row.invalidDraft = true;
        assert.equal(row.poll.status, 'SUCCEEDED');
        assert.equal(row.poll.runId, row.runId);
        assert.equal(row.poll.revisionId, frame.revisionId);
        const pointers = await read('/weeks/' + week + '/plan');
        assert.equal(pointers.activeRevisionId, null);
        assert.equal(pointers.draftRevisionId, frame.revisionId);
        const draft = await read('/plans/' + pointers.planId + '/revisions/' + frame.revisionId);
        assert.equal(draft.state, 'DRAFT');
        assert.ok(draft.sessions.length > 0);
        const taskIds = JSON.parse(fs.readFileSync(path.join(output, id + '-browser-tasks.json'), 'utf8'));
        const expected = draft.sessions.map(session =>
          ['Simulated assignment ' + (taskIds.indexOf(session.taskId) + 1), time.format(new Date(session.startAt)) + ' – ' + time.format(new Date(session.endAt))]);
        assert.deepEqual(frame.cards.map(card => [card.title, card.time.split(' · ')[1].split(' (')[0]]), expected);
        row.invalidDraft = false;
        row.uiMatchesApi = true;
      } else if (row.clicked) {
        row.observedTimeout = await page.evaluate(() => performance.now() - window.w11Timing.clickAt > 60_000);
      }
    }
    assert.ok(row.uiMatchesApi && row.renderMs >= 0 && row.renderMs <= 60_000);
    assert.ok(row.sse.some(stream => stream.status === 200 && stream.type.startsWith('text/event-stream')));
  } finally {
    await browser.close();
  }
}

main().catch(error => {
  row.error = error.message.split('\n')[0];
  console.error(error);
  process.exitCode = 1;
}).finally(() => fs.writeFileSync(path.join(output, id + '-browser.json'), JSON.stringify(row), { flag: 'wx' }));
