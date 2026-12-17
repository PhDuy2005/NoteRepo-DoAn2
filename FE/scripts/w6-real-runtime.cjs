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
    page.on('pageerror',e=>console.error('PAGE ERROR',e.message));
    await page.goto(`${base}/login?redirect=%2Fplanner`,{waitUntil:'networkidle'});
    await page.getByLabel('Tên đăng nhập').fill(process.env.W6_FIXTURE_USERNAME);
    await page.getByLabel('Mật khẩu').fill(process.env.W6_FIXTURE_PASSWORD);
    await page.getByRole('button',{name:'Đăng nhập'}).click();
    try { await page.waitForURL(/\/dashboard|\/planner/); } catch { console.error('LOGIN STATE',page.url(),(await page.locator('body').innerText()).slice(-900)); throw new Error('Synthetic fixture account did not reach an authenticated route.'); }
    await page.goto(`${base}/planner`,{waitUntil:'networkidle'});
    await page.locator('.sf-planner__config').waitFor();
    await page.getByRole('button',{name:'Tạo bản nháp'}).first().click();
    await page.locator('.sf-planner__review-grid').waitFor({timeout:60000});
    await page.getByText('\u0110\u1ec1 xu\u1ea5t d\u00f9ng ph\u01b0\u01a1ng \u00e1n d\u1ef1 ph\u00f2ng').waitFor();
    console.log('RULE_BASED fallback disclosure: PASS');
    await page.screenshot({path:path.join(output,'real-api-draft-1366.png'),fullPage:true});
    await page.setViewportSize({width:375,height:812});
    await page.screenshot({path:path.join(output,'real-api-draft-375.png'),fullPage:true});
    await page.setViewportSize({width:1366,height:1000});
    const rendered = await page.locator('.sf-planner').innerText();
    if (rendered.includes('Không thể tạo hoặc áp dụng bản nháp')) throw new Error('Real API planner returned an error state.');
    const apply = page.getByRole('button',{name:'Áp dụng',exact:true});
    if (await apply.isEnabled()) {
      await apply.click(); const dialog=page.getByRole('dialog'); await dialog.waitFor();
      await page.screenshot({path:path.join(output,'real-api-apply-confirmation-1366.png'),fullPage:true});
      await page.setViewportSize({width:375,height:812});
      await page.screenshot({path:path.join(output,'real-api-apply-confirmation-375.png'),fullPage:true});
      await page.setViewportSize({width:1366,height:1000});
      await page.keyboard.press('Escape'); await dialog.waitFor({state:'hidden'});
      await apply.click(); await page.getByRole('dialog').getByRole('button',{name:'Áp dụng kế hoạch'}).click();
      await page.getByRole('heading',{name:'Kế hoạch đang áp dụng'}).waitFor();
      console.log('REAL API generate/poll/review/apply: PASS');
      await page.getByRole('button',{name:'Tạo bản nháp'}).first().click();
      await page.locator('.sf-planner__review-grid').waitFor({timeout:60000});
      const replacement = page.getByRole('button',{name:'Áp dụng',exact:true});
      if (await replacement.isDisabled()) throw new Error('Replacement draft cannot be applied');
      await replacement.click();
      await page.getByRole('dialog').getByRole('button',{name:'Áp dụng kế hoạch'}).click();
      await page.getByRole('heading',{name:'Kế hoạch đang áp dụng'}).waitFor();
      console.log('REAL API second generate/review/apply: PASS');
      await page.getByRole('button',{name:'Tạo bản nháp'}).first().click();
      await page.locator('.sf-planner__review-grid').waitFor({timeout:60000});
      await page.getByRole('button',{name:'Hủy bản nháp'}).click();
      await page.locator('.sf-planner__review-grid').waitFor({state:'hidden'});
      console.log('REAL API explicit discard: PASS');
    } else {
      console.log('REAL API generate/poll/review: PASS; Apply disabled by current server draft state.');
    }
    console.log('UI origin:', base, '; verify the Vite proxy target from its startup environment.');
  } finally { await browser.close(); }
}
main().catch(e=>{console.error(e);process.exitCode=1;});
