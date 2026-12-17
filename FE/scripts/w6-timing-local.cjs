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
    page.on('response', async r => { if (/\/plans\/\d+\/revisions\/\d+$/.test(new URL(r.url()).pathname) && r.request().method()==='GET') { try { const j=await r.json(); const d=j.data; if (d && d.summary) { console.log('REVISION',JSON.stringify({planId:d.planId,revisionId:d.revisionId,state:d.state,summary:d.summary,sessions:d.sessions.length})); fs.writeFileSync(path.join(output,`normal-revision-${d.revisionId}.json`),JSON.stringify(d,null,2)); } } catch {} } });
    let accepted; page.on('response', r => { if (r.request().method() === 'POST' && r.status() === 202) accepted=Date.now(); }); const start=Date.now();
    await page.getByRole('button',{name:'Tạo bản nháp'}).first().click();
    await page.locator('.sf-planner__review-grid').waitFor({timeout:60000});
    const visible=Date.now(); console.log('TIMING',JSON.stringify({clickToVisibleMs:visible-start,acceptedToVisibleMs:accepted ? visible-accepted : null}));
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
    } else {
      console.log('REAL API generate/poll/review: PASS; Apply disabled by current server draft state.');
    }
    console.log('UI origin:', base);
  } finally { await browser.close(); }
}
main().catch(e=>{console.error(e);process.exitCode=1;});
