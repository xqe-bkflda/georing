#!/usr/bin/env python3
"""零依赖本地代理：给网页版补上百度地图网页搜索的跨域能力。
用法：python3 web/proxy.py [端口，默认 8765]
然后浏览器打开 http://127.0.0.1:8765/
"""
import http.server, socketserver, urllib.request, urllib.parse, gzip, io, sys, re, os

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
ROOT = os.path.dirname(os.path.abspath(__file__))
UA = 'Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36'
ALLOW = ('map.baidu.com', 'photon.komoot.io', 'api.bigdatacloud.net', 'is.autonavi.com')

class Proxy(http.server.BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        if '/fetch?' in self.path: return
        super().log_message(fmt, *args)

    def do_GET(self):
        u = urllib.parse.urlparse(self.path)
        if u.path == '/fetch':
            target = urllib.parse.unquote(urllib.parse.parse_qs(u.query).get('url', [''])[0], encoding='utf-8', errors='replace')
            # 把非 ASCII 字符编码回 %XX，保留已有的 %XX
            target = ''.join(c if ord(c) < 128 else urllib.parse.quote(c) for c in target)
            # 路径里的中文先百分号编码，urllib 不接受非 ASCII URL
            host = urllib.parse.urlparse(target).netloc
            if host not in ALLOW or not target.startswith('https://'):
                self.send_error(400, 'bad target'); return
            try:
                req = urllib.request.Request(target, headers={
                    'User-Agent': UA,
                    'Accept-Language': 'zh-CN,zh;q=0.9',
                    'Accept-Encoding': 'gzip',
                    'Referer': 'https://map.baidu.com/' if 'baidu.com' in host else 'https://www.amap.com/',
                    'Accept': 'text/html,application/xhtml+xml,application/json,*/*',
                })
                with urllib.request.urlopen(req, timeout=18) as r:
                    raw = r.read()
                    ctype = r.headers.get('Content-Type', 'application/octet-stream')
                    if r.headers.get('Content-Encoding') == 'gzip':
                        raw = gzip.decompress(raw)
                body = raw.decode('utf-8', 'ignore')
                # 把百度网页里所有绝对资源链接重写到同源，避免混合内容/跨域失败
                self.send_response(200)
                self.send_header('Content-Type', ctype if 'javascript' in ctype or 'json' in ctype else 'text/html; charset=utf-8')
                self.send_header('Access-Control-Allow-Origin', '*')
                self.send_header('Cache-Control', 'no-store')
                self.end_headers()
                self.wfile.write(body.encode('utf-8'))
            except Exception as e:
                self.send_response(502)
                self.send_header('Access-Control-Allow-Origin', '*')
                self.end_headers()
                self.wfile.write(str(e).encode('utf-8'))
            return
        # static files
        path = u.path.lstrip('/') or 'index.html'
        fp = os.path.join(ROOT, path)
        if not os.path.isfile(fp) or '..' in path:
            self.send_error(404); return
        ctype = 'text/html; charset=utf-8' if fp.endswith('.html') else 'application/octet-stream'
        with open(fp, 'rb') as f: data = f.read()
        self.send_response(200)
        self.send_header('Content-Type', ctype)
        self.end_headers()
        self.wfile.write(data)

class Server(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True

if __name__ == '__main__':
    print(f'圆心网页版：http://127.0.0.1:{PORT}/')
    Server(('127.0.0.1', PORT), Proxy).serve_forever()
