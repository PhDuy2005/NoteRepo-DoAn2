if (process.env.W6_SYNTHETIC_RUNTIME !== 'confirmed' || !process.env.W6_UI || !process.env.W6_API || !process.env.W6_FIXTURE_USERNAME?.startsWith('w6browser_')) throw new Error('Explicit synthetic runtime and fixture required');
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
    page.on('response', async r => { if (r.url().includes('/archive') && r.status() >= 400) console.log('ARCHIVE ERROR HTTP', r.status(), (await r.text()).slice(0, 1000)); });
    page.on('pageerror',e=>console.error('PAGE ERROR',e.message));
    await page.goto(`${base}/login?redirect=%2Fplanner`,{waitUntil:'networkidle'});
    await page.getByLabel('Tên đăng nhập').fill(process.env.W6_FIXTURE_USERNAME);
    await page.getByLabel('Mật khẩu').fill(process.env.W6_FIXTURE_PASSWORD);
    await page.getByRole('button',{name:'Đăng nhập'}).click();
    try { await page.waitForURL(/\/dashboard|\/planner/); } catch { console.error('LOGIN STATE',page.url(),(await page.locator('body').innerText()).slice(-900)); throw new Error('Synthetic fixture account did not reach an authenticated route.'); }
    await page.goto(`${base}/courses`,{waitUntil:'networkidle'});
    const card=page.locator('article').filter({hasText:'Simulated'}).first();
    await card.waitFor();
    console.log('Selected synthetic course:', await card.innerText());
    await card.getByRole('button').last().click();
    const dialog=page.getByRole('dialog'); await dialog.waitFor();
    console.log('Archive preview:', await dialog.innerText());
    console.log('Archive prepare disabled:', await dialog.getByRole('button',{name:'Tạo bản nháp xem trước'}).isDisabled());
    await page.screenshot({path:path.join(output,'archive-preview-1366.png'),fullPage:true});
    await page.setViewportSize({width:375,height:812});
    await page.screenshot({path:path.join(output,'archive-preview-375.png'),fullPage:true});
    await page.setViewportSize({width:1366,height:1000});
    await dialog.getByRole('button',{name:'Tạo bản nháp xem trước'}).click();
    await dialog.getByRole('button',{name:'Lưu trữ và áp dụng'}).waitFor();
    const review = await dialog.innerText(); console.log('Prepared review:',review);
    if (!review.includes('14 tháng 12, 2026') || !review.includes('21 tháng 12, 2026')) throw new Error('Both weeks must be visible in review');
    await page.screenshot({path:path.join(output,'archive-review-1366.png'),fullPage:true});
    await page.setViewportSize({width:375,height:812});
    await page.screenshot({path:path.join(output,'archive-review-375.png'),fullPage:true});
    await dialog.getByRole('button',{name:'Lưu trữ và áp dụng'}).click();
    try { await dialog.waitFor({state:'hidden'}); } catch (e) { console.log('Archive confirmation remained open:', await dialog.innerText()); throw e; }
    console.log('Final archive dialog closed; page:',(await page.locator('body').innerText()).slice(-2000));
    await page.screenshot({path:path.join(output,'archive-result-375.png'),fullPage:true});
  } finally { await browser.close(); }
}
main().catch(e=>{console.error(e);process.exitCode=1;});
