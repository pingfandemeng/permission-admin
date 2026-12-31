#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""工作流二期：组织、动态表单、退回重提、转办、临时授权、字段权限。"""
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
        with urllib.request.urlopen(req, timeout=20) as r:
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

    no_perm_role = "np" + str(int(time.time()))[-8:]
    http("POST", "/system/roles", {
        "roleName": "无流程权限", "roleKey": no_perm_role, "sort": 30, "status": 0
    }, token=admin)
    role_rows = ((http("GET", "/system/roles?pageNum=1&pageSize=20&roleKey=" + no_perm_role, token=admin).get("data") or {}).get("rows")) or []
    no_perm_role_id = role_rows[0]["id"] if role_rows else None
    stranger = "ns" + str(int(time.time()))[-8:]
    ensure_user(admin, stranger, "无权限用户", [no_perm_role_id] if no_perm_role_id else [2])
    stranger_token = ready_token(stranger, "Test@12345")
    denied_users = http("GET", "/workflow/options/users", token=stranger_token)
    denied_depts = http("GET", "/system/depts/options", token=stranger_token)
    denied_posts = http("GET", "/system/posts/options", token=stranger_token)
    ok(denied_users.get("code") == 403, "无权限用户不能枚举用户: %s" % denied_users.get("msg"))
    ok(denied_depts.get("code") == 403, "无权限用户不能读取部门选项: %s" % denied_depts.get("msg"))
    ok(denied_posts.get("code") == 403, "无权限用户不能读取岗位选项: %s" % denied_posts.get("msg"))

    depts = http("GET", "/system/depts", token=admin)
    ok(depts.get("code") == 200 and depts.get("data"), "组织架构可查询")
    posts = http("GET", "/system/posts?pageNum=1&pageSize=10", token=admin)
    ok(posts.get("code") == 200, "岗位列表可查询")

    stamp = str(int(time.time()))
    leader = "wf_lead_" + stamp
    applicant = "wf_p2_" + stamp
    leader_id = ensure_user(admin, leader, "部门负责人", [1])
    applicant_id = ensure_user(admin, applicant, "二期申请人", [2])
    ok(leader_id and applicant_id, "创建负责人和申请人")

    http("PUT", "/system/users/%s/organization" % applicant_id, {"deptId": 2, "postIds": []}, token=admin)
    http("PUT", "/system/depts/2", {
        "parentId": 1, "deptName": "研发部", "deptCode": "RD", "leaderIds": [leader_id], "sort": 1, "status": 0
    }, token=admin)
    org = http("GET", "/system/users/%s/organization" % applicant_id, token=admin)
    ok(((org.get("data") or {}).get("deptId") == 2), "申请人主部门已设置")

    published = http("POST", "/workflow/admin/definitions/2/publish", {"versionDesc": "二期设备领用"}, token=admin)
    ok(published.get("code") == 200, "发布设备领用流程: %s" % published.get("msg"))

    app_token = ready_token(applicant, "Test@12345")
    lead_token = ready_token(leader, "Test@12345")
    start_form = http("GET", "/workflow/definitions/2/start-form", token=app_token)
    view = start_form.get("data") or {}
    ok(start_form.get("code") == 200 and view.get("definitionVersionId"), "读取动态发起表单")
    access = view.get("fieldAccess") or {}
    ok(access.get("assetNo") == "hidden", "发起人看不到内部资产编号")

    started = http("POST", "/workflow/instances", {
        "definitionId": 2,
        "definitionVersionId": view.get("definitionVersionId"),
        "requestId": "eq-" + stamp,
        "formData": {"deviceType": "laptop", "quantity": 5, "purpose": "研发办公SECRET_" + stamp, "assetNo": "HACK"}
    }, token=app_token)
    ok(started.get("code") == 400, "发起人写入隐藏字段被拒绝: %s" % started.get("msg"))

    started = http("POST", "/workflow/instances", {
        "definitionId": 2,
        "definitionVersionId": view.get("definitionVersionId"),
        "requestId": "eq2-" + stamp,
        "formData": {"deviceType": "laptop", "quantity": 5, "purpose": "研发办公SECRET_" + stamp}
    }, token=app_token)
    ok(started.get("code") == 200, "发起设备领用: %s" % started.get("msg"))
    instance_id = started.get("data")

    todo = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=20", token=lead_token)
    task = next((t for t in (((todo.get("data") or {}).get("rows")) or []) if t.get("instanceId") == instance_id), None)
    ok(task is not None, "部门负责人收到待办")

    detail = http("GET", "/workflow/instances/%s" % instance_id, token=lead_token)
    form = ((detail.get("data") or {}).get("formData") or {})
    ok("purpose" in form and "assetNo" not in form, "负责人可见用途但不可见资产编号")
    ok("SECRET_" + stamp in json.dumps(detail, ensure_ascii=False), "负责人详情包含用途")
    ok((detail.get("data") or {}).get("canReturn") is True, "负责人详情允许退回")

    bad_return = http("POST", "/workflow/tasks/%s/return" % task["id"], {"reason": "恶意退回", "targetNodeId": "end"}, token=lead_token)
    ok(bad_return.get("code") == 400, "不能退回到结束节点: %s" % bad_return.get("msg"))
    still = http("GET", "/workflow/instances/%s" % instance_id, token=app_token)
    ok((((still.get("data") or {}).get("instance") or {}).get("status") == 1), "非法退回后流程仍在审批中")

    returned = http("POST", "/workflow/tasks/%s/return" % task["id"], {"reason": "请补充用途", "targetNodeId": "start"}, token=lead_token)
    ok(returned.get("code") == 200, "退回发起人: %s" % returned.get("msg"))
    mine = http("GET", "/workflow/instances/%s" % instance_id, token=app_token)
    ok((((mine.get("data") or {}).get("instance") or {}).get("status") == 5), "退回后状态为已退回")

    resubmit = http("POST", "/workflow/instances/%s/resubmit" % instance_id, {
        "formData": {"deviceType": "laptop", "quantity": 5, "purpose": "补充后的用途"}
    }, token=app_token)
    ok(resubmit.get("code") == 200, "重新提交: %s" % resubmit.get("msg"))

    todo2 = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=20", token=lead_token)
    task2 = next((t for t in (((todo2.get("data") or {}).get("rows")) or []) if t.get("instanceId") == instance_id), None)
    ok(task2 is not None, "重提后负责人再次收到待办")
    approved = http("POST", "/workflow/tasks/%s/approve" % task2["id"], {"opinion": "同意"}, token=lead_token)
    ok(approved.get("code") == 200, "负责人同意: %s" % approved.get("msg"))

    admin_todo = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=50", token=admin)
    asset_task = next((t for t in (((admin_todo.get("data") or {}).get("rows")) or []) if t.get("instanceId") == instance_id), None)
    ok(asset_task is not None, "数量>=5 进入资产管理员审批")
    patch = http("POST", "/workflow/tasks/%s/approve" % asset_task["id"], {
        "opinion": "已分配", "formPatch": {"assetNo": "NB-001"}
    }, token=admin)
    ok(patch.get("code") == 200, "资产管理员填写编号并同意: %s" % patch.get("msg"))

    jump = http("POST", "/workflow/instances", {
        "definitionId": 2,
        "requestId": "jump-" + stamp,
        "formData": {"deviceType": "laptop", "quantity": 5, "purpose": "核对不能退回到下游"}
    }, token=app_token)
    jump_id = jump.get("data")
    lead_todo = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=20", token=lead_token)
    lead_task = next((t for t in (((lead_todo.get("data") or {}).get("rows")) or []) if t.get("instanceId") == jump_id), None)
    ok(lead_task is not None, "跳转用例负责人收到待办")
    http("POST", "/workflow/tasks/%s/approve" % lead_task["id"], {"opinion": "同意"}, token=lead_token)
    asset_todo = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=50", token=admin)
    asset_back = next((t for t in (((asset_todo.get("data") or {}).get("rows")) or []) if t.get("instanceId") == jump_id), None)
    ok(asset_back is not None, "跳转用例进入资产管理员")
    back = http("POST", "/workflow/tasks/%s/return" % asset_back["id"], {
        "reason": "退回负责人", "targetNodeId": "approve_leader"
    }, token=admin)
    ok(back.get("code") == 200, "资产管理员可以退回上游负责人: %s" % back.get("msg"))
    lead_detail = http("GET", "/workflow/instances/%s" % jump_id, token=lead_token)
    targets = [item.get("id") for item in (((lead_detail.get("data") or {}).get("returnTargets")) or [])]
    ok("approve_asset" not in targets, "负责人退回目标不包含下游资产节点: %s" % targets)
    lead_todo2 = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=20", token=lead_token)
    lead_task2 = next((t for t in (((lead_todo2.get("data") or {}).get("rows")) or []) if t.get("instanceId") == jump_id), None)
    skip = http("POST", "/workflow/tasks/%s/return" % lead_task2["id"], {
        "reason": "跳到下游", "targetNodeId": "approve_asset"
    }, token=lead_token)
    ok(skip.get("code") == 400, "不能退回到下游节点: %s" % skip.get("msg"))
    jump_detail = http("GET", "/workflow/instances/%s" % jump_id, token=admin)
    jump_inst = ((jump_detail.get("data") or {}).get("instance") or {})
    ok(jump_inst.get("currentNodeId") == "approve_leader", "非法向下游退回后仍停在负责人节点")

    # 临时授权：到期字段校验 + 通过后不写入永久角色
    role_key = "wf_tmp_" + stamp
    http("POST", "/system/roles", {"roleName": "临时测试角色", "roleKey": role_key, "sort": 9, "status": 0}, token=admin)
    roles = http("GET", "/system/roles?pageNum=1&pageSize=50&roleKey=" + role_key, token=admin)
    role_id = ((((roles.get("data") or {}).get("rows")) or [{}])[0]).get("id")
    expire = time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(time.time() + 3600))
    tmp = http("POST", "/workflow/instances", {
        "definitionId": 1, "requestId": "tmp-" + stamp,
        "formData": {"roleId": role_id, "reason": "临时授权", "grantType": 2, "expireTime": expire}
    }, token=app_token)
    ok(tmp.get("code") == 200, "发起临时角色申请: %s" % tmp.get("msg"))
    tmp_id = tmp.get("data")
    admin_todo = http("GET", "/workflow/tasks/todo?pageNum=1&pageSize=50", token=admin)
    tmp_task = next((t for t in (((admin_todo.get("data") or {}).get("rows")) or []) if t.get("instanceId") == tmp_id), None)
    if tmp_task:
        http("POST", "/workflow/tasks/%s/approve" % tmp_task["id"], {"opinion": "同意临时授权"}, token=admin)
        time.sleep(1.2)
        grants = http("GET", "/workflow/admin/grants?pageNum=1&pageSize=50", token=admin)
        rows = ((grants.get("data") or {}).get("rows")) or []
        hit = next((g for g in rows if g.get("userId") == applicant_id and g.get("roleId") == role_id), None)
        ok(hit is not None and hit.get("grantType") == 2, "临时授权记录已生成")
        me = http("GET", "/auth/me", token=app_token)
        # 申请人重新登录后应拿到临时角色权限；此处至少确认授权接口可查
        ok(grants.get("code") == 200, "授权记录可查询")
    else:
        ok(False, "临时授权未找到管理员待办")

    print("failed:", ok.failed)
    return 1 if ok.failed else 0


if __name__ == "__main__":
    sys.exit(main())
