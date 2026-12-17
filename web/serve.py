#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
单端口启动入口（用于发布/本地预览）：
  - 监听环境变量 PORT（默认 4173），绑定 0.0.0.0
  - 优先提供 web/dist 静态文件，未命中时回退 index.html（支持前端路由直达）
  - /api 开头的请求转发到本地后端 127.0.0.1:8080，后端地址可用 BACKEND 环境变量覆盖
"""
import http.server
import os
import socketserver
import sys
import urllib.error
import urllib.request

# 端口优先级：命令行参数 > 环境变量 PORT > 默认 4173
PORT = int(
    (sys.argv[1] if len(sys.argv) > 1 else None)
    or os.environ.get("PORT")
    or "4173"
)
BACKEND = os.environ.get("BACKEND", "http://127.0.0.1:8080")
DIST = os.path.join(os.path.dirname(os.path.abspath(__file__)), "dist")


class Handler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=DIST, **kwargs)

    def log_message(self, *args):
        pass

    def end_headers(self):
        # 入口 HTML 必须实时校验缓存；带 hash 的静态资源可长缓存
        path = self.path.split("?")[0]
        if path.startswith("/assets/"):
            self.send_header("Cache-Control", "public, max-age=31536000, immutable")
        else:
            self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
            self.send_header("Pragma", "no-cache")
            self.send_header("Expires", "0")
        super().end_headers()

    def _proxy(self):
        length = int(self.headers.get("Content-Length", 0) or 0)
        body = self.rfile.read(length) if length else None
        req = urllib.request.Request(BACKEND + self.path, data=body, method=self.command)
        # 透传鉴权与内容相关请求头（部分网关会剥离 Authorization，故一并透传 X-Token / Cookie）
        for k in ("Authorization", "X-Token", "Cookie", "Content-Type", "User-Agent", "Accept"):
            if self.headers.get(k):
                req.add_header(k, self.headers.get(k))
        try:
            with urllib.request.urlopen(req, timeout=20) as r:
                data = r.read()
                code = r.status
                ct = r.headers.get("Content-Type", "application/json")
        except urllib.error.HTTPError as e:
            data = e.read()
            code = e.code
            ct = e.headers.get("Content-Type", "application/json")
        except Exception as e:  # 后端不可达时返回 JSON，便于前端提示
            data = ('{"code":500,"msg":"后端服务不可达: %s"}' % str(e)).encode("utf-8")
            code = 502
            ct = "application/json; charset=utf-8"
        self.send_response(code)
        self.send_header("Content-Type", ct)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path.startswith("/api"):
            return self._proxy()
        path = self.path.split("?")[0]
        if path != "/" and not os.path.exists(os.path.join(DIST, path.lstrip("/"))):
            self.path = "/index.html"
        return super().do_GET()

    def do_POST(self):
        self._proxy()

    def do_PUT(self):
        self._proxy()

    def do_DELETE(self):
        self._proxy()


socketserver.TCPServer.allow_reuse_address = True
if __name__ == "__main__":
    with socketserver.ThreadingTCPServer(("0.0.0.0", PORT), Handler) as httpd:
        print("Serving on http://0.0.0.0:%d -> %s" % (PORT, BACKEND), flush=True)
        httpd.serve_forever()
