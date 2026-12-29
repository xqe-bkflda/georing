// 在 Chromium 中模拟 desktopBridge（走 main.js 的 httpRequest），端到端验证桌面版页面
const { chromium } = require('/usr/lib/node_modules/playwright');
const https = require('https'), http = require('http'), zlib = require('zlib');
const fs = require('fs');
const src = fs.readFileSync('main.js', 'utf8');
const fn = src.slice(src.indexOf('function httpRequest'), src.indexOf('function createWindow'));
const httpRequest = new Function('https','http','zlib','UA', fn + '; return httpRequest;')(
  https, http, zlib,
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36'
);
(async () => {
  const br = await chromium.launch({ executablePath: '/usr/bin/chromium', headless: true, args: ['--no-sandbox'] });
  const ctx = await br.newContext({ viewport: { width: 1080, height: 820 } });
  await ctx.addInitScript(() => {
    window.desktopBridge = { http: (...a) => window.__http(a), saveImage: (d, f) => { window.__saved = { d, f }; return Promise.resolve({ ok: true }); } };
  });
  const page = await ctx.newPage();
  const errs = [];
  page.on('pageerror', e => errs.push(String(e)));
  await page.exposeFunction('__http', async (url, opt) => httpRequest(url, opt && opt.method, opt && opt.headers, opt && opt.body, opt && opt.timeout));
  await page.route('https://tile.local/**', async route => {
    const m = route.request().url().match(/tile\.local\/(\d+)\/(\d+)\/(\d+)/);
    const z = +m[1], x = +m[2], y = +m[3];
    const u = `https://webrd0${1 + (((x+y)%4)+4)%4}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=7&x=${x}&y=${y}&z=${z}`;
    try { const r = await httpRequest(u, 'GET', {}, null, 15000); await route.fulfill({ status: 200, contentType: 'image/png', body: Buffer.from(r.body, 'binary') }); }
    catch (e) { await route.fulfill({ status: 204, body: '' }); }
  });
  await page.goto('file://' + process.cwd() + '/dist/resources/app/index.html');
  await page.waitForTimeout(500);
  console.log('DISCLAIMER:', await page.evaluate("document.getElementById('disclaimerModal').classList.contains('open')"));
  await page.evaluate('acceptDisclaimer()');
  await page.evaluate(`() => {
    onRowName(0, '北京新中关购物中心'); onRowDist(0, '882');
    addRowAt(0); onRowName(1, '北京中关村大厦'); onRowDist(1, '798');
    addRowAt(1); onRowName(2, '麦当劳中关村南大街店'); onRowDist(2, '1679');
    settings.tol = 10;
  }`);
  await page.click('#btnMainSolve');
  await page.waitForSelector('.cand-item', { timeout: 90000 });
  await page.waitForTimeout(2500);
  const r = await page.evaluate(`() => ({
    lines: rawLines.map(l => ({name:l.name, matched:l.matchedName, status:l.status})),
    hasSolution: lastResult.hasSolution,
    n: lastResult.candidates.length,
    cands: lastResult.candidates.slice(0,3).map(c => ({rms:+c.rms.toFixed(1), score:c.score, place:c.placeName||c.addrText||''})),
    title: document.querySelector('.result-title')?.innerText,
    heatOpaque: (()=>{const d=heatSprite.getContext('2d').getImageData(0,0,heatSprite.width,heatSprite.height).data;let n=0;for(let i=3;i<d.length;i+=4)if(d[i]>180)n++;return n;})()
  })`);
  console.log('RESULT:', JSON.stringify(r, null, 1));
  console.log('ERRORS:', errs);
  await page.screenshot({ path: '/tmp/gbuild/desktop_e2e.png', fullPage: true });
  await br.close();
})();
