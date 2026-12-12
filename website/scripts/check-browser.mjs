import {createServer} from 'node:http';
import {readFile, stat, mkdir} from 'node:fs/promises';
import {join, resolve, extname} from 'node:path';
import assert from 'node:assert/strict';
import {chromium} from 'playwright';

const base = (process.env.SITE_BASE ?? '/retail-pos').replace(/\/$/, '');
const dist = resolve('dist');
const types = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.pdf': 'application/pdf', '.woff2': 'font/woff2', '.wasm': 'application/wasm'};
const server = createServer(async (req, res) => {
  const pathname = decodeURIComponent(new URL(req.url, 'http://localhost').pathname);
  if (!pathname.startsWith(base + '/')) {res.writeHead(404).end(); return;}
  const target = resolve(dist, pathname.slice(base.length + 1));
  if (!target.startsWith(dist + '/') && target !== dist) {res.writeHead(403).end(); return;}
  try {
    const file = (await stat(target)).isDirectory() ? join(target, 'index.html') : target;
    res.setHeader('content-type', types[extname(file)] ?? 'application/octet-stream');
    res.end(await readFile(file));
  } catch {res.writeHead(404).end();}
});
await new Promise((done) => server.listen(0, '127.0.0.1', done));
const origin = process.env.CHECK_ORIGIN?.replace(/\/$/, '') ?? `http://127.0.0.1:${server.address().port}${base}`;
let browser;
try {
  browser = await chromium.launch({headless: true, ...(process.env.CHROMIUM_PATH ? {executablePath: process.env.CHROMIUM_PATH} : {})});
  const page = await browser.newPage({viewport: {width: 1280, height: 800}});
  const screenshots = resolve('../build/reports/website');
  await mkdir(screenshots, {recursive: true});
  await page.goto(origin + '/');
  assert.match(await page.title(), /Retail POS/);
  for (const width of [1280, 390]) {
    await page.setViewportSize({width, height: 844});
    for (const scheme of ['light', 'dark']) {
      await page.emulateMedia({colorScheme: scheme});
      await page.reload();
      assert.equal(await page.locator('html').getAttribute('data-theme'), scheme);
      assert.ok(await page.getByRole('heading', {name: 'Connect what your shop sells, needs and promises.'}).isVisible());
      assert.equal(await page.getByRole('link', {name: 'Download 3.0.0'}).count(), 1);
      assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), 'Landing page overflows the viewport');
      await page.screenshot({path: join(screenshots, `home-${width}-${scheme}.png`), fullPage: true});
    }
  }
  await page.getByRole('link', {name: 'Explore the 3.0.0 release'}).click();
  assert.ok(page.url().endsWith('/releases/3.0.0/'));
  assert.ok(await page.getByRole('heading', {name: '15. A stronger technical foundation'}).isVisible());
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), 'Release notes overflow the viewport');
  await page.screenshot({path: join(screenshots, 'release-390-dark.png'), fullPage: true});
  await page.goto(origin + '/');
  await page.keyboard.press('Tab');
  assert.ok(await page.getByRole('link', {name: 'Skip to content'}).evaluate((element) => element === document.activeElement));
  await page.keyboard.press('Enter');
  assert.ok(page.url().endsWith('#main'));
  await page.getByRole('link', {name: 'Get started'}).click();
  assert.ok(page.url().endsWith('/docs/'));
  await page.setViewportSize({width: 1280, height: 800});
  await page.goto(origin + '/docs/en/use-cases/normal-sale/');
  assert.ok(await page.getByRole('button', {name: 'Print this page'}).isVisible());
  const theme = page.getByLabel('Select theme').first();
  await theme.selectOption('light');
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'light');
  await theme.selectOption('dark');
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'dark');
  await page.emulateMedia({media: 'print'});
  assert.equal(await page.locator('.doc-actions').evaluate((el) => getComputedStyle(el).display), 'none');
  assert.ok(await page.getByRole('heading', {level: 1}).first().isVisible());
  await page.emulateMedia({media: 'screen'});
  const pagefind = await page.evaluate(async (prefix) => {
    const search = await import(`${prefix}/pagefind/pagefind.js`);
    const results = await search.search('barcode');
    return results.results.length;
  }, base);
  assert.ok(pagefind > 0, 'Production Pagefind search did not return results');
  await page.setViewportSize({width: 390, height: 844});
  assert.ok(await page.getByRole('button', {name: 'Print this page'}).isVisible());
  await page.goto(origin + '/docs/ca/use-cases/venda-normal/');
  assert.ok(await page.getByRole('button', {name: 'Imprimeix aquesta pàgina'}).isVisible());
  assert.ok(await page.getByRole('link', {name: 'Descarrega la guia en PDF'}).isVisible());
  for (const [language, slug] of [['en', 'customer-account'], ['ca', 'compte-client']]) {
    await page.goto(`${origin}/docs/${language}/use-cases/${slug}/`);
    assert.ok(await page.getByRole('heading', {level: 1}).first().isVisible());
    const partialId = language === 'ca' ? 'cobrar-només-una-part-del-deute' : 'collect-only-part-of-the-debt';
    assert.equal(await page.locator(`h2[id="${partialId}"]`).count(), 1, 'Partial-collection cross-link anchor is missing');
    for (const width of [1280, 390]) {
      await page.setViewportSize({width, height: 844});
      assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), 'Account guide overflows the viewport');
      const images = page.locator('main img[src*="/docs-assets/"]');
      assert.ok(await images.count() >= 5, 'Missing account-flow screenshots');
      await images.evaluateAll((elements) => Promise.all(elements.map((image) => {
        image.loading = 'eager';
        return image.decode();
      })));
      assert.ok(await images.evaluateAll((elements) => elements.every((image) => image.naturalWidth > 0)), 'Broken account-flow screenshot');
      await page.screenshot({path: join(screenshots, `account-${language}-${width}.png`), fullPage: true});
    }
  }
  console.log('Browser checked landing/release notes, desktop/mobile light/dark layouts, keyboard navigation, EN/CA account guides and screenshots, partial-payment anchors, print view, search, and PDF links.');
} finally {
  await browser?.close();
  server.close();
}
