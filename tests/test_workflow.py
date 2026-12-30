#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""工作流冒烟：发起角色申请、审批通过后追加角色、拒绝不授权、非审批人不能处理。"""
import json
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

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
        with urllib.request.urlopen(req, timeout=15) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            return json.loads(raw)
        except Exception:
            return {"code": e.code, "msg": raw[:200]}


def login(username, password):
    cap = http("GET", "/auth/captcha")
    d = cap.get("data") or {}
    code = redis_get("captcha:" + d["uuid"]) if d.get("enabled") else ""
    return http("POST", "/auth/login", {
        "username": username, "password": password, "code": code, "uuid": d.get("uuid", "")
    })


def change_password(token, old, new):
    return http("PUT", "/system/profile/password", {"oldPassword": old, "newPassword": new}, token)


def ok(cond, msg):
    print(("  OK  " if cond else "  FAIL") + " " + msg)
    if not cond:
        ok.failed += 1


ok.failed = 0


def ensure_user(admin, username, nickname, role_ids):
    http("POST", "/system/users", {
        "username": username, "password": "Test@12345", "nickname": nickname,
        "roleIds": role_ids, "status": 0
    }, token=admin)
    users = http("GET", "/system/users?pageNum=1&pageSize=20&username=" + username, token=admin)
    rows = ((users.get("data") or {}).get("rows")) or []
    return rows[0]["id"] if rows else None


def ready_token(username, password):
    res = login(username, password)
    data = res.get("data") or {}
    token = data.get("token")
    if data.get("needChangePwd"):
        change_password(token, password, "Ready@12345")
        res = login(username, "Ready@12345")
        token = (res.get("data") or {}).get("token")
    return token


def main():
    admin_login = login("admin", "Admin@123")
    ok(admin_login.get("code") == 200, "admin 登录")
    admin = (admin_login.get("data") or {}).get("token")
    if not admin:
        return 1

    stamp = str(int(time.time()))
    role_key = "wf_role_" + stamp
    created = http("POST", "/system/roles", {
        "roleName": "流程测试角色", "roleKey": role_key, "sort": 9, "status": 0
    }, token=admin)
    ok(created.get("code") == 200, "创建测试角色: %s" % created.get("msg"))
    roles = http("GET", "/system/roles?pageNum=1&pageSize=50&roleKey=" + role_key, token=admin)
    role_rows = ((roles.get("data") or {}).get("rows")) or []
    role_id = role_rows[0]["id"] if role_rows else None
    ok(role_id is not None, "拿到测试角色 ID")

    applicant = "wf_app_" + stamp
    outsider = "wf_out_" + stamp
    applicant_id = ensure_user(admin, applicant, "申请人", [2])
    ensure_user(admin, outsider, "路人", [2])
    ok(applicant_id is not None, "创建申请人")

    app_token = ready_token(applicant, "Test@12345")
    out_token = ready_token(outsider, "Test@12345")
    ok(bool(app_token and out_token), "申请人和路人登录并完成改密")

    started = http("POST", "/workflow/instances", {
        "definitionId": 1,
        "requestId": "req-" + stamp,
        "formData": {"roleId": role_id, "reason": "需要测试角色", "grantType": 1}
    }, token=app_token)
    ok(started.get("code") == 200, "发起角色申请: %s" % started.get("msg"))
    instance_id = started.get("data")

    again = http("POST", "/workflow/instances", {
        "definitionId": 1,
        "requestId": "req-" + stamp,
        "formData": {"roleId": role_id, "reason": "重复提交", "grantType": 1}
    }, token=app_token)
    ok(again.get("code") == 200 and again.get("data") == instance_id, "相同 requestId 幂等返回原实例")

    todo = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=20", token=admin)
    rows = ((todo.get("data") or {}).get("rows")) or []
    task = next((t for t in rows if t.get("instanceId") == instance_id), None)
    ok(task is not None, "管理员待办中出现该申请")

    denied = http("POST", "/workflow/tasks/%s/approve" % (task or {}).get("id"), {"opinion": "越权"}, token=out_token)
    ok(denied.get("code") in (403, 400), "非审批人不能同意: %s" % denied.get("msg"))

    approved = http("POST", "/workflow/tasks/%s/approve" % task["id"], {"opinion": "同意"}, token=admin)
    ok(approved.get("code") == 200, "管理员同意: %s" % approved.get("msg"))

    detail = None
    for _ in range(10):
        detail = http("GET", "/workflow/instances/%s" % instance_id, token=app_token)
        status = ((detail.get("data") or {}).get("instance") or {}).get("status")
        biz = ((detail.get("data") or {}).get("instance") or {}).get("businessStatus")
        if status == 2 and biz == 3:
            break
        time.sleep(0.4)
    inst = ((detail or {}).get("data") or {}).get("instance") or {}
    ok(inst.get("status") == 2, "流程状态已通过，实际 %s" % inst.get("status"))
    ok(inst.get("businessStatus") == 3, "业务授权成功，实际 %s" % inst.get("businessStatus"))

    user = http("GET", "/system/users/%s" % applicant_id, token=admin)
    role_ids = ((user.get("data") or {}).get("roleIds")) or []
    ok(2 in role_ids and role_id in role_ids, "审批通过后追加角色且保留原角色: %s" % role_ids)

    rejected_start = http("POST", "/workflow/instances", {
        "definitionId": 1,
        "requestId": "rej-" + stamp,
        "formData": {"roleId": role_id, "reason": "再次申请", "grantType": 1}
    }, token=app_token)
    # 已拥有角色仍允许再次申请，用于验证拒绝路径
    rej_id = rejected_start.get("data")
    todo2 = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=20", token=admin)
    task2 = next((t for t in (((todo2.get("data") or {}).get("rows")) or []) if t.get("instanceId") == rej_id), None)
    if task2:
        rej = http("POST", "/workflow/tasks/%s/reject" % task2["id"], {"opinion": "不同意"}, token=admin)
        ok(rej.get("code") == 200, "拒绝申请")
        detail2 = http("GET", "/workflow/instances/%s" % rej_id, token=app_token)
        ok((((detail2.get("data") or {}).get("instance") or {}).get("status") == 3), "拒绝后流程状态为已拒绝")
    else:
        ok(False, "拒绝用例未找到待办")

    print("== 权限：列表权限不能看详情，发起范围外不能读 start-form ==")
    list_role_key = "wf_list_" + stamp
    http("POST", "/system/roles", {
        "roleName": "仅实例列表", "roleKey": list_role_key, "sort": 20, "status": 0
    }, token=admin)
    list_roles = http("GET", "/system/roles?pageNum=1&pageSize=20&roleKey=" + list_role_key, token=admin)
    list_role_id = (((list_roles.get("data") or {}).get("rows")) or [{}])[0].get("id")
    # 30 是流程管理目录，34 是流程实例菜单，权限为 workflow:instance:list
    assigned = http("PUT", "/system/roles/%s/menus" % list_role_id, {"menuIds": [30, 34]}, token=admin)
    ok(assigned.get("code") == 200, "给测试角色只分配实例列表权限: %s" % assigned.get("msg"))

    viewer = "wf_view_" + stamp
    ensure_user(admin, viewer, "列表查看人", [list_role_id])
    view_token = ready_token(viewer, "Test@12345")
    listed = http("GET", "/workflow/admin/instances?pageNum=1&pageSize=5", token=view_token)
    ok(listed.get("code") == 200, "仅有列表权限可以看实例列表")
    rows = ((listed.get("data") or {}).get("rows")) or []
    leaked = [row for row in rows if row.get("formData")]
    ok(not leaked, "实例列表不返回表单数据")

    detail = http("GET", "/workflow/instances/%s" % instance_id, token=view_token)
    ok(detail.get("code") == 403, "仅有列表权限不能看他人申请详情: %s" % detail.get("msg"))

    admin_detail = http("GET", "/workflow/instances/%s" % instance_id, token=admin)
    ok(admin_detail.get("code") == 200 and ((admin_detail.get("data") or {}).get("formData") or {}).get("reason"),
       "具备详情权限的管理员仍可查看表单")

    scope_key = "wf_scope_" + stamp
    created_def = http("POST", "/workflow/admin/definitions", {
        "categoryId": 1,
        "processName": "范围测试流程",
        "processKey": scope_key,
        "formType": 2,
        "formId": 1,
        "businessType": "ROLE_APPLY",
        "startScope": 2,
        "startScopeConfig": {"scope": 2, "userIds": [1]},
        "draftConfig": {"nodes": [
            {"id": "start", "type": "start", "name": "发起", "next": "approve1"},
            {"id": "approve1", "type": "approve", "name": "审批", "assigneeType": "user", "assigneeIds": [1], "approvalMode": "or", "next": "end"},
            {"id": "end", "type": "end", "name": "结束"}
        ]},
        "advancedConfig": {"forbidSelfApprove": True},
        "status": 0
    }, token=admin)
    ok(created_def.get("code") == 200, "创建限定发起范围的流程: %s" % created_def.get("msg"))
    def_id = created_def.get("data")
    published = http("POST", "/workflow/admin/definitions/%s/publish" % def_id, {"versionDesc": "范围测试"}, token=admin)
    ok(published.get("code") == 200, "发布范围测试流程")
    denied_form = http("GET", "/workflow/definitions/%s/start-form" % def_id, token=app_token)
    ok(denied_form.get("code") == 403, "不在发起范围内不能读取 start-form: %s" % denied_form.get("msg"))
    allowed_form = http("GET", "/workflow/definitions/%s/start-form" % def_id, token=admin)
    form_data = allowed_form.get("data") or {}
    ok(allowed_form.get("code") == 200 and form_data.get("draftConfig"), "范围内用户可以读取表单快照")
    ok(not form_data.get("advancedConfig"), "start-form 不返回高级配置")

    print("failed:", ok.failed)
    return 1 if ok.failed else 0


if __name__ == "__main__":
    sys.exit(main())
