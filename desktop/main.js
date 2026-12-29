const { app, BrowserWindow, ipcMain, dialog, session } = require('electron');
const path = require('path');
const fs = require('fs');
const https = require('https');
const http = require('http');
const zlib = require('zlib');

app.commandLine.appendSwitch('disable-gpu');
app.commandLine.appendSwitch('disable-gpu-compositing');
app.commandLine.appendSwitch('use-gl', 'swiftshader');
app.commandLine.appendSwitch('enable-unsafe-swiftshader');
app.commandLine.appendSwitch('disable-features', 'Vulkan');

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36';

function httpRequest(url, method, headers, body, timeoutMs) {
  return new Promise((resolve, reject) => {
    let u;
    try { u = new URL(url); } catch (e) { reject(e); return; }
    const lib = u.protocol === 'https:' ? https : http;
    const req = lib.request(u, {
      method: method || 'GET',
      headers: Object.assign({
        'User-Agent': UA,
        'Accept-Language': 'zh-CN,zh;q=0.9,en;q=0.8',
        'Accept': '*/*',
        'Accept-Encoding': 'gzip'
      }, headers || {}),
      timeout: timeoutMs || 20000
    }, res => {
      let stream = res;
      const enc = String(res.headers['content-encoding'] || '').toLowerCase();
      if (enc === 'gzip') stream = res.pipe(zlib.createGunzip());
      else if (enc === 'deflate') stream = res.pipe(zlib.createInflate());
      const chunks = [];
      let total = 0;
      stream.on('data', c => { total += c.length; if (total <= 12 * 1024 * 1024) chunks.push(c); });
      stream.on('end', () => {
        const text = Buffer.concat(chunks).toString('utf8');
        resolve({ ok: res.statusCode >= 200 && res.statusCode < 400, status: res.statusCode, body: text });
      });
      stream.on('error', reject);
    });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', reject);
    if (body) req.write(body);
    req.end();
  });
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1080, height: 820, minWidth: 420, minHeight: 620,
    title: '圆心 · 位置圈定',
    backgroundColor: '#F6F4EF',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false
    }
  });

  // 把 https://tile.local/z/x/y.png 重定向到高德真实瓦片（自带 CORS 头，不污染导出画布）
  session.defaultSession.webRequest.onBeforeRequest({ urls: ['https://tile.local/*'] }, (details, cb) => {
    const m = details.url.match(/^https:\/\/tile\.local\/(\d+)\/(\d+)\/(\d+)\.png/);
    if (!m) { cb({ cancel: true }); return; }
    const z = +m[1], x = +m[2], y = +m[3];
    const host = 'webrd0' + (1 + (((x + y) % 4) + 4) % 4) + '.is.autonavi.com';
    const redirectURL = `https://${host}/appmaptile?lang=zh_cn&size=1&scale=1&style=7&x=${x}&y=${y}&z=${z}`;
    cb({ redirectURL });
  });

  win.loadFile(path.join(__dirname, 'index.html'));
}

ipcMain.handle('http', async (ev, url, opt) => {
  try {
    const headers = Object.assign({}, (opt && opt.headers) || {});
    if (url.includes('map.baidu.com')) headers['Referer'] = 'https://map.baidu.com/';
    const r = await httpRequest(url, opt && opt.method, headers, opt && opt.body, opt && opt.timeout);
    return r;
  } catch (e) {
    return { ok: false, status: 0, error: String(e.message || e) };
  }
});

ipcMain.handle('save-image', async (ev, dataUrl, fname) => {
  try {
    const defaultName = (fname || '圆心_结果.png').replace(/[\\/:*?"<>|]/g, '_');
    const r = await dialog.showSaveDialog({
      title: '保存位置圈定结果图',
      defaultPath: path.join(app.getPath('pictures'), defaultName),
      filters: [{ name: 'PNG 图片', extensions: ['png'] }]
    });
    if (r.canceled || !r.filePath) return { ok: false, canceled: true };
    const b64 = String(dataUrl).split(',')[1];
    fs.writeFileSync(r.filePath, Buffer.from(b64, 'base64'));
    return { ok: true, path: r.filePath };
  } catch (e) {
    return { ok: false, error: String(e.message || e) };
  }
});

ipcMain.handle('version', () => app.getVersion());

app.whenReady().then(() => {
  createWindow();
  app.on('activate', () => { if (BrowserWindow.getAllWindows().length === 0) createWindow(); });
});
app.on('window-all-closed', () => { if (process.platform !== 'darwin') app.quit(); });
