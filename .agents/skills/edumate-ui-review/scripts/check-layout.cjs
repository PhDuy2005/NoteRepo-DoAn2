const fs = require('node:fs/promises');
const path = require('node:path');

async function checkLayout(page, selector, out, {
  widths = [320, 375, 768, 1024, 1366, 1920], minPadding, controls,
} = {}) {
  if (!selector || !out || !widths.length) throw new Error('Expected selector, output directory and viewport widths');
  await fs.mkdir(out, { recursive: true });
  const report = [];
  const original = page.viewportSize();
  try {
    for (const width of widths) {
      await page.setViewportSize({ width, height: width < 768 ? 812 : 900 });
      const target = page.locator(selector);
      await target.waitFor({ state: 'visible', timeout: 8000 });
      await target.scrollIntoViewIfNeeded();
      await page.evaluate(async () => {
        await document.fonts.ready;
        await new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      });
      const metrics = await target.evaluate((el, { controls, minPadding }) => {
        const style = getComputedStyle(el);
        const sides = ['Top', 'Right', 'Bottom', 'Left'];
        const measure = (prefix, suffix = '') => sides.map(side => parseFloat(style[prefix + side + suffix]));
        const padding = measure('padding');
        const issues = [];
        const root = document.documentElement;
        const overflow = root.scrollWidth - root.clientWidth;
        if (overflow > 1) issues.push('page overflow');
        if (minPadding != null && padding.some(value => value < minPadding)) issues.push('insufficient padding');
        const boxes = controls ? [...el.querySelectorAll(controls)]
          .filter(node => getComputedStyle(node).visibility !== 'hidden')
          .map(node => node.getBoundingClientRect()).filter(box => box.width && box.height) : [];
        if (controls && boxes.length < 2) issues.push('expected at least two visible controls');
        boxes.forEach((a, i) => {
          for (let j = 0; j < i; j++) {
            const b = boxes[j];
            if (a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom)
              issues.push('overlapping controls ' + j + ' and ' + i);
          }
        });
        return { overflow, innerOverflow: el.scrollWidth - el.clientWidth, padding,
          borders: measure('border', 'Width'), gap: style.gap, controls: boxes.length, issues };
      }, { controls, minPadding });
      await page.screenshot({ path: path.join(out, width + '.png'), animations: 'disabled' });
      report.push({ width, ...metrics });
    }
  } finally {
    if (original) await page.setViewportSize(original);
    await fs.writeFile(path.join(out, 'report.json'), JSON.stringify(report, null, 2));
  }
  const failures = report.filter(row => row.issues.length);
  if (failures.length) throw new Error(JSON.stringify(failures));
  return report;
}
module.exports = { checkLayout };

async function main() {
  const [url, selector, out] = process.argv.slice(2);
  if (!out) throw new Error('Usage: node check-layout.cjs URL SELECTOR OUTPUT_DIR');
  const { chromium } = require('playwright-core');
  const browser = await chromium.launch({ executablePath: process.env.W2_TEST_CHROME });
  try {
    const page = await browser.newPage();
    await page.goto(url, { waitUntil: 'domcontentloaded' });
    if (new URL(page.url()).pathname !== new URL(url).pathname) throw new Error('Unexpected route');
    console.table(await checkLayout(page, selector, out));
    if (new URL(page.url()).pathname !== new URL(url).pathname) throw new Error('Unexpected route');
  } finally {
    await browser.close();
  }
}
if (require.main === module) main().catch(error => {
  console.error(error.message);
  process.exitCode = 1;
});
