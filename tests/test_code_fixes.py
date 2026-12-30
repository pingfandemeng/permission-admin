#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""代码问题回归：强制改密拦截、分配角色权限、业务错误码、会话与文档访问、可信代理 IP。

运行前提：后端以明文模式启动（enforce 加密模式需带加密头，本脚本不适用）：
  CRYPTO_MODE=optional CRYPTO_ENCRYPT_TOKEN=false CRYPTO_ALLOW_PLAINTEXT_TOKEN=true
"""
import base64
import json
import os
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080/api")
ROOT = Path(__file__).resolve().parents[1]


def redis_get(key):
    return subprocess.check_output(["redis-cli", "get", key]).decode().strip()


def redis_ttl(key):
    return int(subprocess.check_output(["redis-cli", "ttl", key]).decode().strip())


def http(method, path, body=None, token=None, headers=None, base=BASE):
    url = base + urllib.parse.quote(path, safe="/?&=:%")
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    if headers:
        for k, v in headers.items():
            req.add_header(k, v)
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            raw = r.read().decode()
            try:
                return json.loads(raw)
            except json.JSONDecodeError:
                return {"code": r.status, "msg": raw[:200], "http": r.status}
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            parsed = json.loads(raw)
            parsed["http"] = e.code
            return parsed
        except json.JSONDecodeError:
            return {"code": e.code, "msg": raw[:200], "http": e.code}


def login(username, password):
    cap = http("GET", "/auth/captcha")
    d = cap.get("data") or {}
    code = ""
    if d.get("enabled"):
        code = redis_get("captcha:" + d["uuid"])
    return http("POST", "/auth/login", {
        "username": username, "password": password, "code": code, "uuid": d.get("uuid", "")
    })


def ok(cond, msg):
    print(("  OK   " if cond else "  FAIL ") + msg)
    if not cond:
        ok.failed += 1


ok.failed = 0


def change_password(token, old, new):
    return http("PUT", "/system/profile/password", {"oldPassword": old, "newPassword": new}, token=token)


def local_ip():
    """取本机非回环 IPv4，用于模拟「非可信来源」请求"""
    try:
        out = subprocess.check_output(["hostname", "-I"]).decode().split()
        for ip in out:
            if ip and not ip.startswith("127.") and ":" not in ip:
                return ip
    except Exception:
        pass
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("10.255.255.255", 1))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return None


def main():
    subprocess.call("redis-cli --scan --pattern 'rate:limit:*' | xargs -r redis-cli del > /dev/null", shell=True)

    admin = login("admin", "Admin@123")
    ok(admin.get("code") == 200, "admin 登录成功")
    token = (admin.get("data") or {}).get("token") or ""
    if not token:
        print("admin 无法登录")
        sys.exit(1)

    print("== 1. 强制改密期间不能访问业务接口 ==")
    uname = "t_fix_%d" % int(time.time())
    created = http("POST", "/system/users", {
        "username": uname, "password": "Test@12345", "nickname": "修复验证",
        "roleIds": [2], "status": 0
    }, token=token)
    ok(created.get("code") == 200, f"新增用户: {created.get('msg')}")
    first = login(uname, "Test@12345")
    t_user = (first.get("data") or {}).get("token") or ""
    ok(first.get("code") == 200 and first["data"].get("needChangePwd") is True, "新用户登录后需要改密")
    blocked = http("GET", "/system/users?pageNum=1&pageSize=1", token=t_user)
    ok(blocked.get("code") == 403, f"未改密访问用户列表被拒绝: code={blocked.get('code')} msg={blocked.get('msg')}")
    me = http("GET", "/auth/me", token=t_user)
    ok(me.get("code") == 200 and me["data"].get("needChangePwd") is True, "未改密仍可读取 /auth/me")
    changed = change_password(t_user, "Test@12345", "Abcd@12345")
    ok(changed.get("code") == 200, f"未改密允许修改本人密码: {changed.get('msg')}")

    print("== 2. 修改用户不能绕过分配角色权限 ==")
    role_key = "editor_%d" % int(time.time())
    role = http("POST", "/system/roles", {
        "roleName": "仅可改用户", "roleKey": role_key, "status": 0, "remark": "回归"
    }, token=token)
    ok(role.get("code") == 200, f"新增角色: {role.get('msg')}")
    roles = http("GET", "/system/roles?pageNum=1&pageSize=50&roleKey=" + role_key, token=token)
    role_id = roles["data"]["rows"][0]["id"]
    # 目录、用户菜单、用户查询、用户修改；不含分配角色 106
    assigned = http("PUT", f"/system/roles/{role_id}/menus", {"menuIds": [1, 2, 101, 103]}, token=token)
    ok(assigned.get("code") == 200, f"角色授权: {assigned.get('msg')}")

    editor = "t_edit_%d" % int(time.time())
    http("POST", "/system/users", {
        "username": editor, "password": "Test@12345", "nickname": "编辑员",
        "roleIds": [role_id], "status": 0
    }, token=token)
    editor_login = login(editor, "Test@12345")
    editor_token = editor_login["data"]["token"]
    change_password(editor_token, "Test@12345", "Abcd@12345")
    editor_login = login(editor, "Abcd@12345")
    editor_token = editor_login["data"]["token"]
    ok(editor_login.get("code") == 200, "编辑员改密后可登录")

    victim = "t_vic_%d" % int(time.time())
    http("POST", "/system/users", {
        "username": victim, "password": "Test@12345", "nickname": "被改用户",
        "roleIds": [2], "status": 0
    }, token=token)
    users = http("GET", "/system/users?pageNum=1&pageSize=20&username=" + victim, token=token)
    victim_id = users["data"]["rows"][0]["id"]
    bypass = http("PUT", f"/system/users/{victim_id}", {
        "nickname": "被改用户", "roleIds": [1]
    }, token=editor_token)
    ok(bypass.get("code") == 403, f"仅有修改权限时不能通过修改接口改角色: code={bypass.get('code')} msg={bypass.get('msg')}")
    detail = http("GET", f"/system/users/{victim_id}", token=token)
    ok(detail.get("code") == 200 and 1 not in (detail["data"].get("roleIds") or []), "被改用户角色未被提升")

    print("== 3. 业务错误返回 400 ==")
    dup = http("POST", "/system/users", {
        "username": "admin", "password": "Test@12345", "nickname": "重复",
        "roleIds": [2], "status": 0
    }, token=token)
    ok(dup.get("code") == 400, f"用户名已存在返回 400: code={dup.get('code')} msg={dup.get('msg')}")

    print("== 4. Redis 会话不保存密码哈希 ==")
    fresh = login("admin", "Admin@123")
    fresh_token = fresh["data"]["token"]
    payload = fresh_token.split(".")[1]
    payload += "=" * (-len(payload) % 4)
    jti = json.loads(base64.urlsafe_b64decode(payload)).get("jti")
    raw = redis_get("login:token:" + jti)
    leaked = ("$2a$" in raw) or ("$2b$" in raw) or ('"password"' in raw)
    ok(not leaked, "登录会话 JSON 不含密码哈希")
    ok(http("GET", "/auth/me", token=fresh_token).get("code") == 200, "去掉密码后会话仍可用")

    print("== 5. 查询参数 _t 不能携带登录令牌 ==")
    via_query = http("GET", "/auth/me?_t=" + fresh_token)
    ok(via_query.get("code") == 401, f"_t 参数不再作为登录凭证: code={via_query.get('code')}")

    print("== 6. 接口文档需要登录 ==")
    doc = http("GET", "/v3/api-docs")
    ok(doc.get("code") == 401, f"未登录访问接口文档被拒绝: code={doc.get('code')} msg={doc.get('msg')}")

    print("== 7. 验证码有效期跟随配置 ==")
    expire = 120
    yml = ROOT / "server" / "src" / "main" / "resources" / "application.yml"
    for line in yml.read_text(encoding="utf-8").splitlines():
        if "expire-seconds:" in line and "JWT" not in line:
            expire = int(line.split(":", 1)[1].strip())
            break
    cap = http("GET", "/auth/captcha")
    uuid = cap["data"]["uuid"]
    ttl = redis_ttl("captcha:" + uuid)
    ok(1 <= ttl <= expire, f"验证码 TTL={ttl}，配置 expire-seconds={expire}")

    print("== 8. X-Forwarded-For 可信代理校验 ==")
    subprocess.call("redis-cli --scan --pattern 'rate:limit:*' | xargs -r redis-cli del > /dev/null", shell=True)
    ip = local_ip()
    if not ip:
        print("  SKIP 无法获取本机非回环 IP")
    else:
        spoofed = "203.0.113.9"
        http("GET", "/auth/captcha", headers={"X-Forwarded-For": spoofed}, base=f"http://{ip}:8080/api")
        spoof_key = redis_get("rate:limit:captcha:" + spoofed)
        real_key = redis_get("rate:limit:captcha:" + ip)
        ok(spoof_key in ("", "(nil)"), f"非可信来源伪造 IP 未计入限流: {spoof_key}")
        ok(real_key not in ("", "(nil)"), f"真实来源 IP 计入限流: {real_key}")

    # 可信代理（127.0.0.1）下 XFF 取最后一段：客户端伪造的第一段不应被采信
    subprocess.call("redis-cli --scan --pattern 'rate:limit:*' | xargs -r redis-cli del > /dev/null", shell=True)
    http("GET", "/auth/captcha", headers={"X-Forwarded-For": "203.0.113.9, 198.51.100.7"})
    spoof_key = redis_get("rate:limit:captcha:203.0.113.9")
    last_key = redis_get("rate:limit:captcha:198.51.100.7")
    ok(spoof_key in ("", "(nil)"), f"可信代理下 XFF 第一段（可伪造）未被采信: {spoof_key}")
    ok(last_key not in ("", "(nil)"), f"可信代理下 XFF 最后一段计入限流: {last_key}")

    print()
    if ok.failed:
        print(f"失败 {ok.failed} 项")
        sys.exit(1)
    print("全部通过")


if __name__ == "__main__":
    main()
