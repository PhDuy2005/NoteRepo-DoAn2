if (process.env.W6_SYNTHETIC_RUNTIME !== 'confirmed' || !process.env.W6_UI || !process.env.W6_API || !process.env.W6_FIXTURE_USERNAME?.startsWith('w6browser_')) throw new Error('Explicit synthetic runtime and fixture required');
const { chromium } = require('playwright-core');
const crypto = require('node:crypto');
(async () => {
 const browser=await chromium.launch({executablePath:'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',headless:true});
 try {
  const page=await browser.newPage(); page.setDefaultTimeout(20000);
  await page.goto(`${process.env.W6_UI}/login`);
  await page.getByLabel('Tên đăng nhập').fill(process.env.W6_FIXTURE_USERNAME); await page.getByLabel('Mật khẩu').fill(process.env.W6_FIXTURE_PASSWORD); await page.getByRole('button',{name:'Đăng nhập'}).click(); await page.waitForURL(/dashboard|planner/);
  await page.goto(`${process.env.W6_UI}/planner`); await page.locator('.sf-planner__config').waitFor();
  const token=await page.evaluate(()=>localStorage.getItem('edumate_access_token')); const headers={Authorization:`Bearer ${token}`};
  const api=page.request; const week='2026-12-14';
  const state=async()=> (await (await api.get(`${process.env.W6_API}/api/v1/weeks/${week}/plan`,{headers})).json()).data;
  const before=await state(); await page.getByRole('button',{name:'Tạo bản nháp'}).first().click(); await page.locator('.sf-planner__review-grid').waitFor({timeout:60000});
  const generated=await state(); if(!generated.draftRevisionId) throw Error('draft missing');
  let r=await api.get(`${process.env.W6_API}/api/v1/profile`,{headers}); let profile=(await r.json()).data; const version=r.headers()['x-input-version'];
  r=await api.patch(`${process.env.W6_API}/api/v1/profile`,{headers:{...headers,'If-Match':`"input-${version}"`},data:{fullName:profile.fullName,studentCode:profile.studentCode,major:profile.major,notes:'Simulated stale regression',timezone:profile.timezone,targetSessionMinutes:profile.targetSessionMinutes,maxDailyMinutes:profile.maxDailyMinutes,preferredPeriod:profile.preferredPeriod,sleepStartMinute:profile.sleepStartMinute,wakeMinute:profile.wakeMinute}}); if(!r.ok()) throw Error('profile patch '+r.status());
  await page.reload(); await page.getByText('Bản nháp đã cũ',{exact:true}).waitFor(); if(await page.getByRole('button',{name:'Áp dụng',exact:true}).isEnabled() || await page.getByRole('button',{name:'Hủy bản nháp'}).isEnabled()) throw Error('stale action enabled');
  await page.getByRole('button',{name:'Tạo bản nháp'}).first().click(); await page.locator('.sf-planner__review-grid').waitFor({timeout:60000}); const after=await state(); if(after.activeRevisionId!==before.activeRevisionId||after.draftRevisionId===generated.draftRevisionId) throw Error('wrong active/draft'); console.log('PASS stale profile edit, disabled actions, regeneration and active pointer preserved');
  const select=page.getByLabel('Tuần lập kế hoạch'); const options=await select.locator('option').all(); const first=await options[0].getAttribute('value'), second=await options[1].getAttribute('value'); await select.selectOption(second); await page.waitForTimeout(1000); await select.selectOption(first); await page.locator('.sf-planner__review-grid').waitFor(); console.log('PASS week switching returned draft');
 } finally { await browser.close(); }
})().catch(e=>{console.error(e);process.exitCode=1});
