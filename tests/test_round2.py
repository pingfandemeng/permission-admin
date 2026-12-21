#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第二轮功能 API 冒烟测试：强制改密/解锁/在线会话/限流/字典/参数/公告/日志。"""
import json
import subprocess
import sys
import time
import urllib.request
import urllib.error
import urllib.parse

BASE = "http://127.0.0.1:8080/api"


def redis_get(key):
    return subprocess.check_output(["redis-cli", "get", key]).decode().strip()


def http(method, path, body=None, token=None):
    url = BASE + urllib.parse.quote(path, safe="/?&=:%")
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        return {"code": e.code, "msg": e.read().decode()[:200]}


def login(username, password):
    cap = http("POST", "/auth/captcha") if False else http("GET", "/auth/captcha")
    d = cap["data"]
    code = ""
    if d.get("enabled"):
        code = redis_get("captcha:" + d["uuid"])
    res = http("POST", "/auth/login", {"username": username, "password": password, "code": code, "uuid": d.get("uuid", "")})
    return res


def ok(cond, msg):
    print(("  ✅ " if cond else "  ❌ ") + msg)
    if not cond:
        ok.failed += 1


ok.failed = 0


def main():
    print("== 1. admin 登录：不需要强制改密 ==")
    r = login("admin", "Admin@123")
    ok(r.get("code") == 200, f"admin 登录成功: {r.get('msg')}")
    d = r.get("data") or {}
    ok(d.get("needChangePwd") is False, f"admin needChangePwd=false (实际 {d.get('needChangePwd')})")
    token = d.get("token") or ""
    me = http("GET", "/auth/me", token=token)
    ok(me.get("code") == 200 and me["data"].get("needChangePwd") is False, "admin /auth/me needChangePwd=false")
    if not token:
        return

    print("== 2. 新建用户 -> 首次登录强制改密 ==")
    uname = "t_pwd_%d" % int(time.time())
    r = http("POST", "/system/users", {
        "username": uname, "password": "Test@12345", "nickname": "测试改密",
        "roleIds": [2], "status": 0
    }, token=token)
    ok(r.get("code") == 200, f"新增用户 {uname}: {r.get('msg')}")
    # 找用户 id
    users = http("GET", "/system/users?pageNum=1&pageSize=50&username=" + uname, token=token)
    uid = users["data"]["rows"][0]["id"]
    ok(users["data"]["rows"][0].get("needChangePwd") == 1, "新用户 needChangePwd=1")

    r = login(uname, "Test@12345")
    ok(r.get("code") == 200, f"新用户登录: {r.get('msg')}")
    d2 = r.get("data") or {}
    ok(d2.get("needChangePwd") is True, f"新用户 needChangePwd=true (实际 {d2.get('needChangePwd')}) tip={d2.get('tip')}")
    t2 = d2.get("token")
    me2 = http("GET", "/auth/me", token=t2)
    ok(me2.get("code") == 200 and me2["data"].get("needChangePwd") is True, "新用户 /auth/me needChangePwd=true")
    blocked = http("GET", "/system/users?pageNum=1&pageSize=10", token=t2)
    ok(blocked.get("code") == 403, f"未改密前业务接口被后端拒绝: code={blocked.get('code')} msg={blocked.get('msg')}")

    print("== 3. 密码策略校验 ==")
    r = http("PUT", "/system/profile/password", {"oldPassword": "Test@12345", "newPassword": "123456"}, token=t2)
    ok(r.get("code") != 200, f"弱口令被拒绝: {r.get('msg')}")
    r = http("PUT", "/system/profile/password", {"oldPassword": "Test@12345", "newPassword": uname + "x1"}, token=t2)
    ok(r.get("code") != 200, f"含用户名被拒绝: {r.get('msg')}")
    r = http("PUT", "/system/profile/password", {"oldPassword": "Test@12345", "newPassword": "Abcd@12345"}, token=t2)
    ok(r.get("code") == 200, f"合法新密码修改成功: {r.get('msg')}")
    # 改密后旧 token 应被踢下线
    me2b = http("GET", "/auth/me", token=t2)
    ok(me2b.get("code") == 401, f"改密后旧 token 失效: code={me2b.get('code')}")
    r = login(uname, "Abcd@12345")
    ok(r.get("code") == 200 and r["data"].get("needChangePwd") is False, "改密后再次登录不再强制改密")
    t2 = r["data"]["token"]

    print("== 4. 在线会话 + 强制下线 ==")
    r = http("GET", "/system/online", token=token)
    ok(r.get("code") == 200 and len(r["data"]) >= 2, f"在线列表条数={len(r.get('data') or [])}")
    cur = [x for x in r["data"] if x.get("current")]
    ok(len(cur) == 1 and cur[0]["username"] == "admin", "当前会话标记正确")
    target = [x for x in r["data"] if x["username"] == uname]
    ok(len(target) >= 1, f"可见新用户会话 {len(target)} 个")
    r = http("DELETE", "/system/online/" + target[0]["tokenId"], token=token)
    ok(r.get("code") == 200, f"强制下线: {r.get('msg')}")
    r = http("GET", "/auth/me", token=t2)
    ok(r.get("code") == 401, f"被踢下线的 token 失效: code={r.get('code')}")

    print("== 5. 登录锁定 + 解锁 ==")
    for i in range(5):
        login(uname, "WrongPwd@1")
    r = login(uname, "Abcd@12345")
    ok(r.get("code") != 200, f"连续失败后被锁定: code={r.get('code')} msg={r.get('msg')}")
    r = login(uname.upper(), "Abcd@12345")
    ok(r.get("code") != 200, f"改变用户名大小写无法绕过锁定: code={r.get('code')} msg={r.get('msg')}")
    users = http("GET", "/system/users?pageNum=1&pageSize=50&username=" + uname, token=token)
    row = users["data"]["rows"][0]
    ok(row.get("locked") is True and row.get("lockRemainSeconds", 0) > 0, f"列表显示锁定 locked={row.get('locked')} remain={row.get('lockRemainSeconds')}")
    r = http("PUT", f"/system/users/{uid}/unlock", token=token)
    ok(r.get("code") == 200, f"解锁: {r.get('msg')}")
    r = login(uname, "Abcd@12345")
    ok(r.get("code") == 200, f"解锁后可登录: {r.get('msg')}")

    print("== 6. 参数配置 ==")
    r = http("GET", "/system/configs?pageNum=1&pageSize=50", token=token)
    ok(r.get("code") == 200 and r["data"]["total"] >= 6, f"参数列表 total={r['data']['total']}")
    # 新增 + 修改 + 删除
    key = "sys.test.%d" % int(time.time())
    r = http("POST", "/system/configs", {"configName": "测试参数", "configKey": key, "configValue": "1", "remark": "冒烟"}, token=token)
    ok(r.get("code") == 200, f"新增参数: {r.get('msg')}")
    r = http("GET", "/system/configs?pageNum=1&pageSize=10&configKey=" + key, token=token)
    cid = r["data"]["rows"][0]["id"]
    r = http("PUT", "/system/configs/" + str(cid), {"configName": "测试参数2", "configKey": key, "configValue": "2", "remark": "改"}, token=token)
    ok(r.get("code") == 200, f"修改参数: {r.get('msg')}")
    r = http("DELETE", "/system/configs/" + str(cid), token=token)
    ok(r.get("code") == 200, f"删除参数: {r.get('msg')}")
    # 内置参数不可删
    builtin_id = [c for c in http("GET", "/system/configs?pageNum=1&pageSize=50", token=token)["data"]["rows"] if c["configKey"] == "sys.log.retentionDays"][0]["id"]
    r = http("DELETE", "/system/configs/" + str(builtin_id), token=token)
    ok(r.get("code") != 200, f"内置参数不可删: {r.get('msg')}")

    print("== 7. 字典管理 ==")
    dtype = "test_dict_%d" % int(time.time())
    r = http("POST", "/system/dict-types", {"dictName": "测试字典", "dictType": dtype, "status": 0, "remark": "冒烟"}, token=token)
    ok(r.get("code") == 200, f"新增字典类型: {r.get('msg')}")
    types = http("GET", "/system/dict-types?pageNum=1&pageSize=10&dictType=" + dtype, token=token)
    tid = types["data"]["rows"][0]["id"]
    r = http("POST", "/system/dict-data", {"dictType": dtype, "dictLabel": "选项A", "dictValue": "a", "dictSort": 1, "status": 0}, token=token)
    ok(r.get("code") == 200, f"新增字典数据: {r.get('msg')}")
    r = http("GET", "/system/dict-data/type/" + dtype, token=token)
    ok(r.get("code") == 200 and len(r["data"]) == 1, f"按类型取字典数据: {len(r.get('data') or [])}")
    dup = http("POST", "/system/dict-data", {"dictType": dtype, "dictLabel": "选项A2", "dictValue": "a", "dictSort": 2, "status": 0}, token=token)
    ok(dup.get("code") != 200, f"同类型重复字典值被拒绝: {dup.get('msg')}")
    did = r["data"][0]["id"]
    r = http("PUT", "/system/dict-data/" + str(did), {
        "dictType": "not_exist_%d" % int(time.time()), "dictLabel": "选项A", "dictValue": "a", "status": 0
    }, token=token)
    ok(r.get("code") != 200, f"字典数据修改为不存在的类型被拒绝: {r.get('msg')}")
    r = http("DELETE", "/system/dict-types/" + str(tid), token=token)
    ok(r.get("code") != 200, f"类型下有数据不可删: {r.get('msg')}")
    http("DELETE", "/system/dict-data/" + str(did), token=token)
    r = http("DELETE", "/system/dict-types/" + str(tid), token=token)
    ok(r.get("code") == 200, f"清空后删除类型: {r.get('msg')}")

    print("== 8. 通知公告 + 未读 ==")
    r = http("POST", "/system/notices", {"title": "冒烟公告", "noticeType": 1, "status": 0, "content": "这是一条测试公告"}, token=token)
    ok(r.get("code") == 200, f"新增公告: {r.get('msg')}")
    nid = http("GET", "/system/notices?pageNum=1&pageSize=10&title=冒烟公告", token=token)["data"]["rows"][0]["id"]
    before = http("GET", "/system/notices/unread-count", token=token)
    ok(before.get("code") == 200, f"未读数量接口: {before.get('data')}")
    my = http("GET", "/system/notices/my", token=token)
    ok(my.get("code") == 200 and any(n["id"] == nid for n in my["data"]), "我的公告列表含新公告")
    r = http("POST", f"/system/notices/{nid}/read", token=token)
    ok(r.get("code") == 200, f"标记已读: {r.get('msg')}")
    after = http("GET", "/system/notices/unread-count", token=token)
    ok(after.get("data") == before.get("data") - 1, f"未读数减一: {before.get('data')} -> {after.get('data')}")
    r = http("POST", "/system/notices/read-all", token=token)
    ok(r.get("code") == 200 and http("GET", "/system/notices/unread-count", token=token).get("data") == 0, "全部已读后未读=0")
    r = http("DELETE", "/system/notices/" + str(nid), token=token)
    ok(r.get("code") == 200, f"删除公告: {r.get('msg')}")

    print("== 9. 接口限流（连续请求验证码触发 429） ==")
    hit = None
    for i in range(80):
        rr = http("GET", "/auth/captcha")
        if rr.get("code") == 429:
            hit = (i + 1, rr.get("msg"))
            break
    ok(hit is not None, f"验证码限流触发: {hit}")
    # 清掉限流 key，避免影响后续测试
    subprocess.call("redis-cli --scan --pattern 'rate:limit:*' | xargs -r redis-cli del > /dev/null", shell=True)

    print("== 10. 登录日志独立接口 ==")
    r = http("GET", "/system/login-logs?pageNum=1&pageSize=5", token=token)
    ok(r.get("code") == 200 and r["data"]["total"] > 0, f"登录日志列表 total={r['data']['total']}")
    r = http("GET", "/system/oper-logs?pageNum=1&pageSize=5", token=token)
    ok(r.get("code") == 200, f"操作日志列表 total={r['data']['total']}")

    print("== 11. 普通管理员不能分配超级管理员角色 ==")
    ts = int(time.time())
    role_key = "escal_%d" % ts
    r = http("POST", "/system/roles", {"roleName": "越权测试", "roleKey": role_key, "status": 0}, token=token)
    ok(r.get("code") == 200, f"新增测试角色: {r.get('msg')}")
    roles = http("GET", "/system/roles?pageNum=1&pageSize=10&roleKey=" + role_key, token=token)
    rid = roles["data"]["rows"][0]["id"]
    # 只授予用户新增权限 + 用户管理菜单
    r = http("PUT", f"/system/roles/{rid}/menus", {"menuIds": [2, 102]}, token=token)
    ok(r.get("code") == 200, f"给测试角色授权: {r.get('msg')}")
    esc_name = "t_esc_%d" % ts
    r = http("POST", "/system/users", {
        "username": esc_name, "password": "Test@12345", "nickname": "越权测试",
        "roleIds": [rid], "status": 0
    }, token=token)
    ok(r.get("code") == 200, f"新增普通管理员用户: {r.get('msg')}")
    esc_users = http("GET", "/system/users?pageNum=1&pageSize=10&username=" + esc_name, token=token)
    esc_uid = esc_users["data"]["rows"][0]["id"]
    esc_login = login(esc_name, "Test@12345")
    esc_token = (esc_login.get("data") or {}).get("token") or ""
    r = http("PUT", "/system/profile/password", {"oldPassword": "Test@12345", "newPassword": "Abcd@12345"}, token=esc_token)
    ok(r.get("code") == 200, f"普通管理员完成强制改密: {r.get('msg')}")
    esc_login = login(esc_name, "Abcd@12345")
    esc_token = (esc_login.get("data") or {}).get("token") or ""
    r = http("POST", "/system/users", {
        "username": "t_hack_%d" % ts, "password": "Hack@12345", "nickname": "提权测试",
        "roleIds": [1], "status": 0
    }, token=esc_token)
    ok(r.get("code") != 200, f"普通管理员分配超级管理员角色被拒绝: {r.get('msg')}")
    http("DELETE", f"/system/users/{esc_uid}", token=token)
    http("DELETE", f"/system/roles/{rid}", token=token)

    print("== 12. 普通管理员不能借角色授权自我提权 ==")
    r = http("POST", "/system/roles", {"roleName": "提权测试", "roleKey": "escal2_%d" % ts, "status": 0}, token=token)
    ok(r.get("code") == 200, f"新增提权测试角色: {r.get('msg')}")
    rid2 = r.get("data")
    r = http("PUT", f"/system/roles/{rid2}/menus", {"menuIds": [1, 3, 201, 202, 203, 204, 205]}, token=token)
    ok(r.get("code") == 200, f"给提权测试角色授角色管理权限: {r.get('msg')}")
    esc2_name = "t_esc2_%d" % ts
    r = http("POST", "/system/users", {
        "username": esc2_name, "password": "Test@12345", "nickname": "提权测试2",
        "roleIds": [rid2], "status": 0
    }, token=token)
    ok(r.get("code") == 200, f"新增提权测试用户: {r.get('msg')}")
    esc2_users = http("GET", "/system/users?pageNum=1&pageSize=10&username=" + esc2_name, token=token)
    esc2_uid = esc2_users["data"]["rows"][0]["id"]
    esc2_login = login(esc2_name, "Test@12345")
    esc2_token = (esc2_login.get("data") or {}).get("token") or ""
    r = http("PUT", "/system/profile/password", {"oldPassword": "Test@12345", "newPassword": "Abcd@12345"}, token=esc2_token)
    ok(r.get("code") == 200, f"提权测试用户完成强制改密: {r.get('msg')}")
    esc2_login = login(esc2_name, "Abcd@12345")
    esc2_token = (esc2_login.get("data") or {}).get("token") or ""
    all_menus = http("GET", "/system/menus", token=token)["data"] or []
    ids = []
    def _walk(nodes):
        for n in nodes or []:
            ids.append(n["id"])
            _walk(n.get("children"))
    _walk(all_menus)
    r = http("PUT", f"/system/roles/{rid2}/menus", {"menuIds": ids}, token=esc2_token)
    ok(r.get("code") != 200, f"普通管理员给角色授全量菜单被拒绝: {r.get('msg')}")
    http("DELETE", f"/system/users/{esc2_uid}", token=token)
    http("DELETE", f"/system/roles/{rid2}", token=token)

    print()
    if ok.failed:
        print(f"❌ 失败 {ok.failed} 项")
        sys.exit(1)
    print("✅ 全部通过")


if __name__ == "__main__":
    main()
