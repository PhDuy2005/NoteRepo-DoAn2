// Uses the QA-owned synthetic fixture account against the isolated local API.
// Never logs, stores, or screenshots credentials or access tokens.
const { chromium } = require('playwright-core');
const path = require('node:path');
const fs = require('node:fs');
const base = process.env.W6_UI || 'http://127.0.0.1:5173';
const output = process.env.W6_REAL_EVIDENCE || path.resolve(__dirname, '../../.tmp/w6-real');
async function main() {
  if (!process.env.W6_FIXTURE_USERNAME || !process.env.W6_FIXTURE_PASSWORD) throw new Error('Set W6_FIXTURE_USERNAME and W6_FIXTURE_PASSWORD from the ignored QA fixture file.');
  fs.mkdirSync(output,{recursive:true});
  const browser = await chromium.launch({executablePath:process.env.W2_TEST_CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',headless:true});
  try {
    const page = await browser.newPage({viewport:{width:1366,height:1000}}); page.setDefaultTimeout(20000);
    page.on('response', r => { if (r.url().includes('/api/v1/auth/')) console.log('AUTH HTTP', new URL(r.url()).pathname, r.status()); });
    page.on('pageerror',e=>console.error('PAGE ERROR',e.message));
    await page.goto(`${base}/login?redirect=%2Fplanner`,{waitUntil:'networkidle'});
    await page.getByLabel('Tên đăng nhập').fill(process.env.W6_FIXTURE_USERNAME);
    await page.getByLabel('Mật khẩu').fill(process.env.W6_FIXTURE_PASSWORD);
    await page.getByRole('button',{name:'Đăng nhập'}).click();
    try { await page.waitForURL(/\/dashboard|\/planner/); } catch { console.error('LOGIN STATE',page.url(),(await page.locator('body').innerText()).slice(-900)); throw new Error('Synthetic fixture account did not reach an authenticated route.'); }
    await page.goto(`${base}/tasks`,{waitUntil:'networkidle'});
    await page.getByRole('button',{name:'\u0054\u1ea1o c\u00f4ng vi\u1ec7c'}).first().click();
    const field=page.getByLabel('H\u1ea1n ch\u00f3t (gi\u1edd Vi\u1ec7t Nam)');
    await field.waitFor();
    console.log('Date input accessible label:', await field.getAttribute('aria-label'));
    console.log('Task deadline required:', await field.getAttribute('required') !== null);
    await page.locator('.task-form button[type=submit]').click();
    console.log('Task validation errors:', await page.locator('.task-form [role=alert]').count());
    await page.screenshot({path:path.join(output,'task-date-1366.png'),fullPage:true});
    await page.setViewportSize({width:375,height:812});
    await page.screenshot({path:path.join(output,'task-date-375.png'),fullPage:true});
    await field.click();
    await page.waitForTimeout(600);
    console.log('Date picker visible:', await page.locator('[data-datepicker-instance]').count());
    await page.screenshot({path:path.join(output,'task-date-picker-375.png'),fullPage:true});
  } finally { await browser.close(); }
}
main().catch(e=>{console.error(e);process.exitCode=1;});
