// Synthetic browser fixtures for W6 Planner review. No real account or API data is used.
const { chromium } = require('playwright-core');
const path = require('node:path');
const fs = require('node:fs');

const base = process.env.W6_UI || 'http://127.0.0.1:5173';
const out = process.env.W6_VISUAL_DIR || path.resolve(__dirname, '../../.tmp/w6-visual');
const weekStart = '2026-12-14';
const token = 'synthetic-visual-review-token';
const profile = { id: 9001, username: 'w6_visual_fixture', enabled: true, roles: ['USER'], createdAt: '2026-12-16T00:00:00Z', updatedAt: '2026-12-16T00:00:00Z' };
const courses = [{ id: 1, name: 'Cơ sở dữ liệu', code: 'DB', instructor: null, color: '#4765BC', archivedAt: null }];
const tasks = [{ id: 11, courseId: 1, title: 'Thiết kế lược đồ', type: 'PROJECT', deadlineAt: '2026-12-20T23:59:00Z', estimatedMinutes: 240, remainingMinutes: 180, importance: 4.2, status: 'IN_PROGRESS', completedAt: null, archivedAt: null }];
const allocation = (id, day, start, end) => ({ allocationId: id, logicalSessionId: id + 100, taskId: 11, startAt: `2026-12-${String(day).padStart(2,'0')}T${start}:00Z`, endAt: `2026-12-${String(day).padStart(2,'0')}T${end}:00Z`, pinned: false, source: 'RULE_BASED', reasonFacts: { text: 'Khung giờ phù hợp và kết thúc kịp hạn nộp.', deadlineAt: '2026-12-20T10:00:00Z' }, overrideOriginAllocationId: null });
let scenario = 'fallback-overload';
let applied = false;
let discarded = false;
let archiveFixture = false;
function envelope(data, status = 200) { return { statusCode: status, error: null, message: 'ok', data }; }
async function main() {
  fs.mkdirSync(out, { recursive: true });
  const browser = await chromium.launch({ executablePath: process.env.W2_TEST_CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', headless: true });
  try {
    const context = await browser.newContext({ viewport: { width: 1366, height: 1000 } });
    await context.addInitScript(value => localStorage.setItem('edumate_access_token', value), token);
    const page = await context.newPage();
    const metrics = [];
    page.on('pageerror', e => console.error('PAGE ERROR', e.message));
    page.on('console', message => { if (message.type() === 'error') console.error('CONSOLE', message.text()); });
    await page.route('**/api/v1/**', async route => {
      const url = new URL(route.request().url()); const p = url.pathname.replace('/api/v1','');
      let data = {}; let status = 200; const headers = { 'Content-Type': 'application/json', 'X-Input-Version': '4' };
      if (archiveFixture && ['/plans/3/revisions/50','/plans/3/revisions/4','/plans/4/revisions/51'].includes(p)) headers['X-Input-Version'] = '7';
      if (p === '/courses/1/archive-impact' || (p === '/tasks' && url.searchParams.has('courseId'))) headers['X-Input-Version'] = '7';
      if (archiveFixture && p === '/tasks/12') headers['X-Input-Version'] = '7';
      if (p === '/courses/1/archive-plan-drafts') headers['X-Input-Version'] = '7';
      if (p === '/courses/1/archive-and-apply') headers['X-Input-Version'] = '8';
      if (p === '/auth/account') data = profile;
      else if (p === '/courses') { const rows = url.searchParams.get('archived') === 'true' ? [] : courses; data = { items: rows, page: Number(url.searchParams.get('page') || 0), size: 100, totalElements: rows.length, totalPages: rows.length ? 1 : 0 }; }
      else if (p === '/courses/1/archive-impact') data = { courseId:1,inputVersion:7,linkedTaskIds:[11],affectedTaskIds:[11],affectedSessionIds:[51],blocked:false,confirmationFingerprint:'archive-fingerprint' };
      else if (p === '/courses/1/archive-plan-drafts' && route.request().method() === 'POST') data = { courseId:1,inputVersion:7,confirmationFingerprint:'archive-fingerprint',revisions:[{planId:3,weekStart:'2026-12-14',revisionId:50,baseActiveRevisionId:4},{planId:4,weekStart:'2026-12-21',revisionId:51,baseActiveRevisionId:null}] };
      else if (p === '/courses/1/archive-and-apply' && route.request().method() === 'POST') data = { courseId:1,inputVersion:8,confirmationFingerprint:'archive-fingerprint',revisions:[{planId:3,weekStart:'2026-12-14',revisionId:50,baseActiveRevisionId:4},{planId:4,weekStart:'2026-12-21',revisionId:51,baseActiveRevisionId:null}] };
      else if (p === '/tasks') { const rows = url.searchParams.get('archived') === 'true' ? [] : tasks; data = { items: rows, page: Number(url.searchParams.get('page') || 0), size: 20, totalElements: rows.length, totalPages: rows.length ? 1 : 0 }; }
      else if (archiveFixture && p === '/tasks/12') data = { id:12,courseId:2,title:'Luyện truy vấn SQL',type:'ASSIGNMENT',deadlineAt:'2026-12-19T23:59:00Z',estimatedMinutes:60,remainingMinutes:60,importance:3,status:'PENDING',completedAt:null,archivedAt:null };
      else if (p === `/weeks/${weekStart}/plan`) data = { planId: 3, weekStart, activeRevisionId: applied ? 5 : 4, draftRevisionId: applied || discarded ? null : scenario === 'empty' ? 6 : 5 };
      else if (archiveFixture && ['/plans/3/revisions/50','/plans/3/revisions/4','/plans/4/revisions/51'].includes(p)) {
        const base = p.endsWith('/4'); const secondWeek = p.startsWith('/plans/4/');
        const history={...allocation(30,15,'09','10'),logicalSessionId:130};
        const pinnedFuture={...allocation(31,16,'09','10'),logicalSessionId:131,taskId:11,pinned:true};
        const otherCourse={...allocation(32,17,'09','10'),logicalSessionId:132,taskId:12};
        const sessions = base ? [history,pinnedFuture,otherCourse] : secondWeek ? [] : [history,otherCourse];
        data = { planId: secondWeek ? 4 : 3, revisionId: base ? 4 : secondWeek ? 51 : 50, revisionNo: base ? 1 : 2, state: base ? 'ACTIVE' : 'DRAFT', source: base ? 'RULE_BASED' : 'MANUAL', baseActiveRevisionId: base ? null : 4, inputVersion: 7, stale: false, weekStart: secondWeek ? '2026-12-21' : weekStart, summary: { provenance:'MANUAL', demandMinutes:60, capacityMinutes:240, capacityKind:'UPPER_BOUND', allocatedMinutes:sessions.length*60, shortfallMinutes:0, tasks:[], archivePreparation:!base, courseId:1, confirmationFingerprint:'archive-fingerprint' }, sessions, warnings:[], diff:{added:[],removed:base?[31]:[],moved:[],unchanged:[130,132]}, rulesVersion:'fixture', zoneId:'Asia/Ho_Chi_Minh' };
      }
      else if (p === '/plans/3/revisions/4' || p === '/plans/3/revisions/5' || p === '/plans/3/revisions/6') {
        const active = p.endsWith('/4') || (applied && p.endsWith('/5')); const empty = p.endsWith('/6');
        if (scenario === 'request-error' && !active) { status = 503; data = { code:'SERVICE_UNAVAILABLE', message:'Unavailable', requestId:'synthetic', fieldErrors:{} }; await route.fulfill({ status, headers, body: JSON.stringify(envelope(data,status)) }); return; }
        const warnings = scenario === 'no-capacity' ? [{ code: 'NO_CAPACITY', severity: 'WARNING', taskId: null, minutes: null, evidence: null }] : scenario === 'fallback-overload' ? [{ code: 'UNSCHEDULED_DEMAND', severity: 'WARNING', taskId: 11, minutes: null, evidence: null }] : [];
        const weekBoundary = { ...allocation(20,13,'17','18'), startAt:'2026-12-13T17:00:00Z', endAt:'2026-12-13T18:00:00Z' };
        const sessionRows = active ? [weekBoundary] : empty || scenario === 'no-capacity' ? [] : [allocation(21,16,'14','15'), allocation(22,17,'14','15')];
        const allocated = sessionRows.reduce((sum,s) => sum+(Date.parse(s.endAt)-Date.parse(s.startAt))/60000,0);
        data = { planId: 3, revisionId: active ? 4 : empty ? 6 : 5, revisionNo: active ? 1 : 2, state: active ? 'ACTIVE' : 'DRAFT', source: scenario === 'fallback-overload' ? 'RULE_BASED' : 'AI', baseActiveRevisionId: 4, inputVersion: 4, stale: scenario === 'stale', weekStart, cutoffAt: null, createdAt: '2026-12-16T10:00:00Z', appliedAt: null, summary: { provenance: scenario === 'fallback-overload' ? 'RULE_BASED' : 'AI', demandMinutes: 180, capacityMinutes: scenario === 'no-capacity' ? 0 : 360, capacityKind: 'UPPER_BOUND', allocatedMinutes: allocated, shortfallMinutes: Math.max(0,180-allocated), tasks: [{taskId:11,demandMinutes:180,allocatedMinutes:allocated,shortfallMinutes:Math.max(0,180-allocated),reasonCode:allocated<180?'UNSCHEDULED_DEMAND':'NONE'}] }, sessions: sessionRows, warnings, diff: { added: [21,22], removed: [], moved: [], unchanged: [] }, rulesVersion: 'fixture', zoneId: 'Asia/Ho_Chi_Minh' };
      } else if (p === '/planning-runs') { status = 202; headers.Location = '/api/v1/planning-runs/99'; data = { runId: 99, weekStart, status: 'QUEUED', revisionId: null, errorCode: null }; }
      else if (p === '/planning-runs/99/events') { await route.fulfill({ status: 200, headers: { 'Content-Type': 'text/event-stream' }, body: `event: status\ndata: ${JSON.stringify({ runId: 99, weekStart, status: 'SUCCEEDED', revisionId: 5, errorCode: null })}\n\n` }); return; }
      else if (p === '/planning-runs/99') data = { runId: 99, weekStart, status: 'SUCCEEDED', revisionId: 5, errorCode: null };
      else if (['/plans/3/revisions/50','/plans/3/revisions/4','/plans/4/revisions/51'].includes(p)) {
        const base = p.endsWith('/4'); const secondWeek = p.startsWith('/plans/4/'); const sessions = base ? [allocation(30,15,'09','10')] : [];
        data = { planId: secondWeek ? 4 : 3, revisionId: base ? 4 : secondWeek ? 51 : 50, revisionNo: base ? 1 : 2, state: base ? 'ACTIVE' : 'DRAFT', source: base ? 'RULE_BASED' : 'MANUAL', baseActiveRevisionId: base ? null : 4, inputVersion: 7, stale: false, weekStart: secondWeek ? '2026-12-21' : weekStart, summary: { provenance:'MANUAL', demandMinutes:0, capacityMinutes:240, capacityKind:'UPPER_BOUND', allocatedMinutes:0, shortfallMinutes:0, tasks:[], archivePreparation:!base, courseId:1, confirmationFingerprint:'archive-fingerprint' }, sessions, warnings:[], diff:{added:[],removed:base?[30]:[],moved:[],unchanged:[]}, rulesVersion:'fixture', zoneId:'Asia/Ho_Chi_Minh' };
      }
      else if (p === '/plans/3/revisions/5/discard') { discarded = true; status = 204; }
      else if (p === '/plans/3/revisions/5/apply' && route.request().method() === 'POST') { applied = true; discarded = false; data = { planId:3, revisionId:5, inputVersion:4, appliedAt:'2026-12-16T10:30:00Z' }; }
      else if (p.startsWith('/profile')) data = { fullName:'Fixture', studentCode:null, major:null, notes:null, timezone:'Asia/Ho_Chi_Minh', targetSessionMinutes:60, maxDailyMinutes:240, preferredPeriod:'EVENING', sleepStartMinute:1380, wakeMinute:420, inputVersion:4, createdAt:'2026-12-16T00:00:00Z', updatedAt:'2026-12-16T00:00:00Z' };
      await route.fulfill({ status, headers, body: status === 204 ? '' : JSON.stringify(envelope(data, status)) });
    });
    for (const item of [
      { name: 'active-draft-fallback-overload', value: 'fallback-overload', widths: [1366,375,320] },
      { name: 'empty-draft', value: 'empty', widths: [1366] },
      { name: 'stale-draft', value: 'stale', widths: [1366] },
      { name: 'no-capacity', value: 'no-capacity', widths: [1366] },
      { name: 'request-error', value: 'request-error', widths: [1366] },
    ]) {
      scenario = item.value;
      applied = false; discarded = false;
      for (const width of item.widths) {
        await page.setViewportSize({ width, height: 1000 });
        await page.goto(`${base}/planner`, { waitUntil: 'networkidle' });
        try { await page.locator('.sf-planner').waitFor({ timeout: 10000 }); } catch { console.error('ROUTE STATE', page.url(), (await page.locator('body').innerText()).slice(0, 1200)); throw new Error('Planner route did not render'); }
        if (item.value === 'fallback-overload') await page.getByText('Đề xuất dùng phương án dự phòng').waitFor();
        if (item.value === 'fallback-overload') {
          const panel = page.locator('section').filter({ has: page.getByRole('heading', { name: 'Lý do phân bổ' }) });
          await panel.getByText('Khung giờ phù hợp và kết thúc kịp hạn nộp.').first().waitFor();
          await panel.getByText('Hạn chót 17:00 · 20/12/2026').first().waitFor();
        }
        if (item.value === 'stale') await page.getByText('Bản nháp đã cũ').waitFor();
        if (item.value === 'no-capacity') await page.getByText('Không có sức chứa phù hợp').waitFor();
        if (item.value === 'empty') await page.getByText('Bản nháp không có phiên hợp lệ').waitFor();
        if (item.value === 'request-error') {
          await page.getByText('Không thể hoàn tất thao tác kế hoạch').waitFor();
          if ((await page.locator('.sf-planner').innerText()).includes('mẫu')) throw new Error('Real API error state still contains mock/sample wording');
        }
        if (!await page.locator('.sf-planner__config').count()) throw new Error('Planner config did not render');
        if (['fallback-overload','stale','no-capacity'].includes(item.value)) await page.locator('.sf-planner__review-grid').waitFor();
        if (item.value === 'fallback-overload' && width === 1366) await page.getByText('Thứ 2 · 00:00 – 01:00').waitFor();
        const pageMetrics = await page.evaluate(() => ({ width: innerWidth, documentWidth: document.documentElement.scrollWidth, horizontalOverflow: document.documentElement.scrollWidth > innerWidth, hasPageError: !!document.querySelector('.sf-planner [data-state="error"]') }));
        const file = path.join(out, `${item.name}-${width}.png`);
        await page.screenshot({ path: file, fullPage: true });
        console.log(`${item.name} ${width}: ${file}`);
        metrics.push({ scenario: item.name, ...pageMetrics });
        if (pageMetrics.horizontalOverflow) throw new Error(`Horizontal page overflow at ${width}px`);
      }
    }
    scenario = 'fallback-overload'; applied = false; discarded = false;
    await page.setViewportSize({ width: 1366, height: 1000 }); await page.goto(`${base}/planner`, { waitUntil: 'networkidle' }); await page.locator('.sf-planner__review-grid').waitFor();
    const start = page.getByRole('button', { name: 'Tạo bản nháp' }).first(); await start.click(); await page.getByText('Đề xuất dùng phương án dự phòng').waitFor();
    const apply = page.getByRole('button', { name: 'Áp dụng', exact: true }); await apply.click(); const dialog = page.getByRole('dialog'); await dialog.waitFor();
    await page.screenshot({ path: path.join(out,'apply-confirmation-1366.png'), fullPage: true });
    await page.keyboard.press('Escape'); await dialog.waitFor({ state:'hidden' });
    await apply.click(); await page.getByRole('dialog').getByRole('button', { name:'Áp dụng kế hoạch' }).click();
    await page.getByRole('heading', { name:'Kế hoạch đang áp dụng' }).waitFor(); await page.getByText('Chưa có bản nháp kế hoạch tuần').waitFor();
    console.log('mock generate/poll/apply confirmation: PASS; Escape restored review; apply receipt updated active week');
    archiveFixture = true; await page.goto(`${base}/courses`, { waitUntil:'networkidle' }); await page.locator('.courses-page').waitFor();
    await page.getByRole('button', { name:'Lưu trữ' }).first().click();
    try { await page.getByRole('dialog').waitFor({timeout:8000}); } catch { console.error('COURSE STATE', (await page.locator('body').innerText()).slice(-1200)); throw new Error('Archive impact dialog did not open'); }
    await page.getByRole('dialog').getByRole('button', { name:'Tạo bản nháp xem trước' }).click();
    try { await page.getByText('Tuần học chịu ảnh hưởng').waitFor({timeout:8000}); } catch { console.error('ARCHIVE PREP STATE',(await page.locator('body').innerText()).slice(-1500)); throw new Error('Archive preparation review did not render'); }
    await page.screenshot({ path:path.join(out,'archive-apply-confirmation-1366.png'),fullPage:true });
    if (!(await page.getByText('14 tháng 12, 2026').count()) || !(await page.getByText('21 tháng 12, 2026').count())) throw new Error('Archive confirmation omitted an impacted week');
    if (!(await page.getByText('1 phiên sẽ được gỡ khỏi lịch đang áp dụng').count()) || !(await page.getByText('đã ghim').count()) || !(await page.getByText('1 phiên liên kết vẫn được giữ trong bản kế hoạch').count())) throw new Error('Archive confirmation did not distinguish removed/pinned/preserved sessions');
    await page.getByRole('dialog').getByRole('button', { name:'Lưu trữ và áp dụng' }).click();
    console.log('mock archive preparation review + multi-week confirmation: PASS');
    fs.writeFileSync(path.join(out, 'layout-metrics.json'), JSON.stringify({ source: 'synthetic intercepted API fixtures', route: '/planner', metrics }, null, 2));
    await context.close();
  } finally { await browser.close(); }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
