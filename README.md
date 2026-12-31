# 权限管理后台 · 启动指南

> Spring Boot 2.7.18 + JDK 8 · MySQL 8 · Redis · Vue 3 + Element Plus
> 初始账号：`admin / Admin@123`（上线前务必修改）

## 目录结构

```
permission-admin/
├── docs/设计文档.md            # 架构/库表/接口清单
├── sql/permission_admin.sql   # 初始化脚本（V1：7 张表 + 初始数据）
├── sql/migrations/V2__feature_round2.sql  # 增量升级脚本（字典/参数/公告/在线会话/新权限点，可重复执行）
├── sql/migrations/V5__workflow.sql        # 工作流表、菜单与角色申请种子流程
├── tests/test_round2.py       # 第二轮功能 API 冒烟测试
├── server/                    # 后端 Maven 工程
├── web/                       # 前端 Vite 工程
└── README.md
```

## 1. 准备中间件

```bash
# MySQL 8：建库并导入数据（脚本内含 CREATE DATABASE）
mysql -uroot -p < sql/permission_admin.sql
# 增量升级（第二期功能，已有库也要执行）
mysql -uroot -p < sql/migrations/V2__feature_round2.sql
# 工作流（已有库也要执行）
mysql -uroot -p < sql/migrations/V5__workflow.sql
# 工作流二期：组织、表单设计器、协作审批、临时授权、异常中心
mysql -uroot -p < sql/migrations/V6__workflow_phase2.sql

# Redis 6/7：默认 127.0.0.1:6379，无密码即可
redis-server --daemonize yes
```

## 2. 启动后端

```bash
cd server

# 通过环境变量注入配置（不写死在代码里）
export MYSQL_HOST=127.0.0.1 MYSQL_PORT=3306 MYSQL_DB=permission_admin \
       MYSQL_USER=root MYSQL_PASSWORD=你的密码
export REDIS_HOST=127.0.0.1 REDIS_PORT=6379 REDIS_PASSWORD=
export JWT_SECRET=$(openssl rand -base64 48)   # 生产必须换成随机长密钥

mvn -DskipTests package
java -jar target/permission-admin-server.jar
```

启动后：接口地址 `http://localhost:8080/api`，接口文档 `http://localhost:8080/api/doc.html`

## 3. 启动前端

```bash
cd web
pnpm install      # 或 npm install
pnpm dev          # http://localhost:5173，/api 已代理到 8080
```

生产构建：`pnpm build`，产物在 `web/dist`，用 Nginx 托管并把 `/api` 反代到后端即可。

Nginx 参考：

```nginx
server {
  listen 80;
  root /usr/share/nginx/html;           # 放 web/dist 内容
  location / { try_files $uri $uri/ /index.html; }
  location /api/ {
    proxy_pass http://127.0.0.1:8080/api/;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Real-IP $remote_addr;
    # 后端只在请求来自 security.trusted-proxies 时采信 X-Forwarded-For，并取末尾地址
    # （proxy_add_x_forwarded_for 会把代理看到的真实客户端追加在末尾，客户端自行伪造的第一段不会被采信）。
    # 若希望完全以代理看到的地址为准，可改为：proxy_set_header X-Forwarded-For $remote_addr;
  }
}
```

## 4. 核心流程验证（Postman / curl）

1. `GET /api/auth/captcha` 拿 `uuid` + 图片
2. `POST /api/auth/login` 传 `username / password / code / uuid` → 拿 `token`
3. 后续请求带 `Authorization: Bearer <token>`
4. `GET /api/auth/me` → 用户信息 + 角色 + 权限集合 + 菜单树
5. 无权限调接口返回 `{"code":403,"msg":"无权限访问"}`

## 5. 配置项（`server/src/main/resources/application.yml`）

| 配置 | 默认 | 说明 |
|---|---|---|
| `captcha.enabled` | `true` | 图形验证码开关，`false` 一键关闭 |
| `captcha.expire-seconds` | `120` | 验证码有效期（秒） |
| `login.max-fail-count` | `5` | 连续失败 5 次锁定 |
| `login.lock-minutes` | `10` | 锁定时长（分钟） |
| `jwt.secret` | 占位默认值 | **生产必须用 `JWT_SECRET` 环境变量覆盖** |
| `jwt.expire-seconds` | `7200` | 登录有效期（秒） |

> 以下参数已迁到「系统管理 → 参数配置」页（存 `sys_config`，改完即时生效，Redis 缓存 `sys:config`）：
> `sys.log.retentionDays`（日志保留天数，默认 90，0 表示不清理）、`sys.login.maxFailCount`（默认 5）、
> `sys.login.lockMinutes`（默认 10）、`sys.rate.limit.login`（登录限流/分钟/IP，默认 20，0 不限）、
> `sys.rate.limit.captcha`（验证码限流/分钟/IP，默认 60）、`sys.password.maxLength`（默认 64）、
> `sys.rate.limit.crypto.init`（握手初始化限流/分钟/IP，默认 300）、`sys.rate.limit.crypto.handshake`（握手提交限流/分钟/IP，默认 120）。
> 配置文件里的 `login.max-fail-count` / `login.lock-minutes` 仍作为兜底。

### 5.1 国密接口加密（`crypto.*`）

握手（SM2）→ 报文 SM4-CBC + HMAC-SM3（Encrypt-then-MAC）→ 时间戳 ±300s + nonce 防重放。

| 环境变量 / 配置 | 默认 | 说明 |
|---|---|---|
| `CRYPTO_ENABLED` / `crypto.enabled` | `true` | 总开关，`false` 等价 `mode=off` |
| `CRYPTO_MODE` / `crypto.mode` | `optional` | `off` 关闭 / `optional` 未带 `X-Crypto-*` 时按明文放行 / `enforce` 强制加密 |
| `CRYPTO_ENCRYPT_TOKEN` / `crypto.encrypt-token` | `false` | JWT 走 `X-Crypto-Auth` 加密传输（enforce 下建议 `true`） |
| `CRYPTO_ALLOW_PLAINTEXT_TOKEN` | `true` | `false` 时拒绝明文 `Authorization`/`X-Token`（返回 5009） |
| `CRYPTO_SM2_ENC_KEY_ID` / `_PUBLIC_KEY` / `_PRIVATE_KEY` | 空 | SM2 加密密钥对（客户端用它加密 masterKey） |
| `CRYPTO_SM2_SIGN_KEY_ID` / `_PUBLIC_KEY` / `_PRIVATE_KEY` | 空 | SM2 签名密钥对（握手响应签名，前端用公钥验签） |

- **生成密钥**：在 `server/` 下 `mvn -q -DskipTests compile` 后执行
  `java -cp target/classes:$HOME/.m2/repository/org/bouncycastle/bcprov-jdk18on/1.78.1/bcprov-jdk18on-1.78.1.jar com.example.permission.security.crypto.tool.CryptoKeyGenerator [keyIdSuffix]`
  （也可在 IDE 里直接运行 `CryptoKeyGenerator.main`），输出两组 SM2 密钥对应的环境变量与前端 `VITE_CRYPTO_SIGN_KEYS`。
- **前端验签公钥**：`web/.env.development`、`web/.env.production` 的 `VITE_CRYPTO_SIGN_KEYS`（只含公钥，可提交；构建期注入）。
- **本机演示配置**：`server/config/crypto-dev.env`（权限 600，已 gitignore）设置 `enforce + encrypt-token + 禁止明文 Token`；`boot.sh` / `start-all.sh` 会自动加载。**生产请重新生成密钥并注入自己的环境变量。**
- **排除路径**：`crypto.exclude-paths` 默认仅 `/crypto/**`（握手）、`/auth/captcha`（登录前取验证码）、接口文档与 `/error`；其它接口（含 `/auth/login`）都走加密协议。
- **协议错误码**（HTTP 400，5008 用 413，明文 `R` 返回）：`5001 HANDSHAKE_INVALID`、`5002 SESSION_EXPIRED`、`5003 TIMESTAMP_INVALID`、`5004 REPLAY`、`5005 SIGN_INVALID`、`5006 DECRYPT_FAILED`、`5007 UNSUPPORTED_ALG`、`5008 PAYLOAD_TOO_LARGE`、`5009 TOKEN_REQUIRED`。业务 401/403 仍以加密信封返回。
- 前端收到 5001/5002/5003 自动清会话重新握手并重试一次；5004–5009 不重试。

## 6. 功能清单

**第一期**
- RBAC（用户-角色-菜单/按钮）、接口级 `@PreAuthorize` 鉴权、图形验证码、登录日志、操作日志、个人中心

**第二期（V2 增量）**
- **账号安全**：密码策略校验（长度 6~64、不能含用户名、弱口令表、不能全同/连续字符）；首次登录或管理员重置密码后**强制改密**（admin 永不触发）；用户列表显示「已锁定 + 剩余秒数」并支持**账号解锁**；在线会话管理（查看在线用户、**强制下线**）；登录/验证码接口 **Redis 固定窗口限流**（超限返回 `code=429`）
- **系统管理**：字典管理（类型/数据两级，类型编码变更同步数据，重复值校验）、参数配置（内置参数不可删，改后刷新缓存已即时生效）、通知公告（管理端 CRUD + 用户端「我的公告」、未读角标、标记已读/全部已读）
- **日志**：登录日志拆分为独立页面（权限点 `system:loginlog:list/remove`）；日志定时清理任务每天 02:00 按 `sys.log.retentionDays` 删除过期操作/登录日志

**工作流**
- 工作台：发起审批、我的待办、我的已办、我发起的、抄送我的
- 流程管理：分类、表单、流程定义（草稿/发布/版本快照）、流程实例与终止
- 审批能力：指定用户/角色、或签/会签/依次审批、条件分支、撤回、拒绝
- 首个业务：角色权限申请。审批通过后**追加**角色，不覆盖已有角色；超级管理员角色不可申请；申请人不能自审

**工作流二期（V6）**
- 组织架构、岗位、用户主部门/岗位；审批人支持部门负责人、上级负责人、指定部门岗位
- 拖拽式动态表单设计器、字段级权限、发布快照
- 退回、转办、加签、委托、催办、超时提醒
- 临时角色到期即时失效，授权记录可提前回收
- 异常中心：无人审批、业务失败可认领、重试、关闭

## 7. 验证

```bash
python3 tests/test_round2.py              # 需要后端已启动在 127.0.0.1:8080，且本机有 redis-cli（明文 API 回归，建议 CRYPTO_MODE=optional 时跑）
python3 tests/test_workflow.py            # 工作流：发起、审批、追加授权、拒绝、越权拦截
python3 tests/test_workflow_phase2.py     # 工作流二期：组织解析、动态表单、退回重提、字段权限、临时授权
cd server && mvn -q -Dtest=CryptoVectorTest test   # 后端国密固定向量单测（7 项）
cd web && pnpm test:crypto                # 前端国密契约测试（10 项，固定向量）
cd web && SIGN_PUB=<服务端签名公钥hex> node tests/crypto.e2e.mjs  # enforce 模式端到端（22 项：握手/加密登录/Token 加密/错误码/重放/重试）
```
覆盖：admin 免强制改密、新用户强制改密与密码策略、改密踢下线、在线用户/强制下线、登录锁定与解锁、参数 CRUD 与内置保护、字典 CRUD 与重复校验、公告未读/已读、接口限流 429、登录日志独立接口。

## 8. 本期边界

已做：见上。
未做（后续可扩展）：数据权限、多租户、ABAC 策略引擎、用户导入导出、并行网关、外部通知渠道。
