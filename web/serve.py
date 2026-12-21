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

    # 不向后端透传的逐跳头（长度/连接由 urllib 自行处理；不带 Accept-Encoding 避免压缩破坏签名校验）
    HOP_BY_HOP = {
        "host", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
        "te", "trailers", "transfer-encoding", "upgrade", "content-length",
        "accept-encoding", "expect",
    }

    def _proxy(self):
        length = int(self.headers.get("Content-Length", 0) or 0)
        body = self.rfile.read(length) if length else None
        # 保留原始 path+query（不做 URL 重编码），否则国密请求签名会因 query 变化而失败
        req = urllib.request.Request(BACKEND + self.path, data=body, method=self.command)
        # 透传全部业务头：含 Authorization / X-Token / Cookie / X-Crypto-*（部分网关会剥离 Authorization）
        for k, v in self.headers.items():
            if k.lower() in self.HOP_BY_HOP:
                continue
            req.add_header(k, v)
        upstream_headers = None
        try:
            with urllib.request.urlopen(req, timeout=20) as r:
                data = r.read()
                code = r.status
                ct = r.headers.get("Content-Type", "application/json")
                upstream_headers = r.headers
        except urllib.error.HTTPError as e:
            data = e.read()
            code = e.code
            ct = e.headers.get("Content-Type", "application/json")
            upstream_headers = e.headers
        except Exception as e:  # 后端不可达时返回 JSON，便于前端提示
            data = ('{"code":500,"msg":"后端服务不可达: %s"}' % str(e)).encode("utf-8")
            code = 502
            ct = "application/json; charset=utf-8"
        self.send_response(code)
        # 回传国密协议响应头（前端验签/解密必需）
        if upstream_headers is not None:
            for k, v in upstream_headers.items():
                if k.lower().startswith("x-crypto-"):
                    self.send_header(k, v)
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
