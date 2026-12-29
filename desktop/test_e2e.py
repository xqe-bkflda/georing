import asyncio, json, subprocess
from playwright.async_api import async_playwright

def node_http(url, method='GET'):
    js = """const https=require('https'),http=require('http'),zlib=require('zlib'),fs=require('fs');
const src=fs.readFileSync('main.js','utf8');
const fn=src.slice(src.indexOf('function httpRequest'),src.indexOf('function createWindow'));
const f=new Function('https','http','zlib','UA',fn+'; return httpRequest;')(https,http,zlib,'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/134 Safari/537.36');
f(process.argv[1], process.argv[2], {'Referer':'https://map.baidu.com/'}, null, 20000).then(r=>process.stdout.write(JSON.stringify({ok:r.ok,status:r.status,body:r.body})));"""
    r = subprocess.run(['node','-e',js,url,method],capture_output=True,text=True,timeout=30)
    return json.loads(r.stdout)

async def main():
    async with async_playwright() as p:
        br = await p.chromium.launch(executable_path='/usr/bin/chromium', headless=True, args=['--no-sandbox'])
        ctx = await br.new_context(viewport={'width': 1080, 'height': 820})
        page = await ctx.new_page()
        errs=[]; page.on('pageerror', lambda e: errs.append(str(e)))
        await page.add_init_script("""window.desktopBridge = {
          http: (url, opt) => window.__http(url, opt && opt.method),
          saveImage: (d, f) => { window.__saved = { d, f }; return Promise.resolve({ ok: true }); }
        };""")
        await page.expose_function('__http', lambda u, m: asyncio.to_thread(node_http, u, m or 'GET'))
        async def tile(route):
            import re
            z,x,y = map(int, re.search(r'tile\.local/(\d+)/(\d+)/(\d+)', route.request.url).groups())
            u=f'https://webrd0{1+(((x+y)%4)+4)%4}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=7&x={x}&y={y}&z={z}'
            try:
                r=await asyncio.to_thread(node_http,u)
                await route.fulfill(status=200, content_type='image/png', body=r['body'].encode('latin1'))
            except Exception:
                await route.fulfill(status=204, body=b'')
        await page.route('https://tile.local/**', tile)
        await page.goto('file://' + __import__('os').path.abspath('dist/resources/app/index.html'))
        await page.wait_for_timeout(500)
        print('DISCLAIMER:', await page.evaluate("document.getElementById('disclaimerModal').classList.contains('open')"))
        await page.evaluate('acceptDisclaimer()')
        await page.evaluate("""() => {
          onRowName(0, '北京新中关购物中心'); onRowDist(0, '882');
          addRowAt(0); onRowName(1, '北京中关村大厦'); onRowDist(1, '798');
          addRowAt(1); onRowName(2, '麦当劳中关村南大街店'); onRowDist(2, '1679');
          settings.tol = 10;
        }""")
        await page.click('#btnMainSolve')
        await page.wait_for_selector('.cand-item', timeout=90000)
        await page.wait_for_timeout(3000)
        r = await page.evaluate("""() => ({
          lines: rawLines.map(l => ({name:l.name, matched:l.matchedName, status:l.status})),
          hasSolution: lastResult.hasSolution,
          n: lastResult.candidates.length,
          cands: lastResult.candidates.slice(0,3).map(c => ({rms:+c.rms.toFixed(1), score:c.score, place:c.placeName||c.addrText||''})),
          title: document.querySelector('.result-title')?.innerText,
          heatOpaque: (()=>{const d=heatSprite.getContext('2d').getImageData(0,0,heatSprite.width,heatSprite.height).data;let n=0;for(let i=3;i<d.length;i+=4)if(d[i]>180)n++;return n;})()
        })""")
        print('RESULT:', json.dumps(r, ensure_ascii=False, indent=1))
        print('ERRORS:', errs)
        await page.screenshot(path='/tmp/gbuild/desktop_e2e.png', full_page=True)
        await br.close()

asyncio.run(main())
