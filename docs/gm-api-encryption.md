# 国密接口加密完整方案

> 适用项目：`permission-admin`（Spring Boot 2.7 + JDK 8 + Vue 3 + Vite + MySQL + Redis）  
> 已确认约束：**全量业务接口**、**仅配置文件托管密钥**、**仅应用层国密（暂不要求 HTTPS/国密 TLS）**

---

## 1. 结论摘要

采用 **SM2 + SM3 + SM4 混合加密**，不直接用 SM2 加密业务报文：

| 用途 | 算法 | 说明 |
|---|---|---|
| 会话密钥交换 | SM2 | 客户端生成随机主密钥，用服务端 SM2 公钥加密后提交握手；仅握手时使用，避免每请求 SM2 的性能开销 |
| 报文加密 | SM4-CBC + PKCS#7 | 128 位密钥、16 字节随机 IV；前端通用 `sm-crypto` 稳定支持，跨端风险低 |
| 完整性/认证 | HMAC-SM3 | Encrypt-then-MAC；先验 MAC 再解密，避免 padding oracle |
| 密钥派生 | SM3-KDF | 由 32 字节主密钥 + `sessionId` + 用途标签派生独立 `encKey`、`macKey` |
| 防重放 | SM3 + Redis | 时间戳窗口 ±300 秒 + 随机 nonce 一次性写入 Redis |
| 握手认证 | SM2 签名 | 服务端用 SM2 签名私钥签名握手响应，前端用构建期固定的 SM2 验签公钥校验，防握手公钥被替换 |

关键决策：

1. **全量业务接口加密**：除 `/api/crypto/**`、接口文档、`/error`、`OPTIONS` 外，所有 `/api/**` 的请求体和响应体走统一加密信封；`GET` 查询参数不加密，但响应加密，敏感数据不得放 URL。
2. **同时保护 JWT**：因为明确不要求 HTTPS，`Authorization`/`X-Token`/Cookie/`_t` 中的 JWT 若明文传输会被窃听。方案在 `encrypt-token=true` 时将 JWT 放入 `X-Crypto-Auth`（SM4 加密），并在请求 HMAC 中覆盖；`mode=enforce` 时前端不再发送明文 Token 和 `pm_token` Cookie。
3. **三档模式**：`off`（关闭）、`optional`（灰度，兼容明文客户端）、`enforce`（强制）。默认配置为 `optional`，生产完成验证后切换 `enforce`。
4. **密钥仅来自配置**：不引入 KMS/HSM 依赖；服务端 SM2 私钥通过环境变量或受限权限外部配置文件注入，绝不提交仓库；启动时校验密钥格式和公私钥匹配，`enforce` 缺失密钥时快速失败。
5. **必须明确的残余风险**：仅应用层加密无法替代 TLS。无 HTTPS 时，能篡改前端 JS 的主动 MITM 可以绕过前端固定公钥；JWT 虽加密，但 localStorage 仍受 XSS 影响。生产环境仍建议至少启用 HTTPS（或国密 TLS/网关）。

---

## 2. 现状分析（基于源码）

### 2.1 后端请求/响应链路

| 文件 | 现状 | 对加密改造的影响 |
|---|---|---|
| `server/src/main/java/com/example/permission/config/SecurityConfig.java:37-80` | 白名单含 `/auth/login`、`/auth/captcha`、文档、`/error`；`JwtAuthenticationFilter` 加在 `UsernamePasswordAuthenticationFilter` 前；`anyRequest().authenticated()` | 需新增 `/crypto/**` 白名单；`CryptoFilter` 必须位于 `JwtAuthenticationFilter` 之前，才能先解密请求/Token 并包裹安全错误响应 |
| `server/src/main/java/com/example/permission/security/JwtAuthenticationFilter.java:28-80` | `@Component` + `OncePerRequestFilter`；按 `Authorization → X-Token → Cookie(pm_token) → _t` 收集 Token；`finally` 清空 `SecurityContext` | 需支持从解密后的请求属性读取 Token；注意 `@Component` Filter 可能被 Spring Boot 自动注册为 Servlet Filter，新增 `CryptoFilter` 不要重复注册 |
| `server/src/main/java/com/example/permission/security/RestAuthenticationEntryPoint.java:25-32` | 直接 `response.getWriter().write(R.fail(401,...))` | 不经过 `@RestControllerAdvice`；`CryptoFilter` 必须包裹响应才能把 401 JSON 也加密 |
| `server/src/main/java/com/example/permission/security/RestAccessDeniedHandler.java:25-32` | 直接写 403 JSON | 同上 |
| `server/src/main/java/com/example/permission/common/exception/GlobalExceptionHandler.java:20-89` | 业务异常/校验/403/404/500 统一返回 `R`，多数 HTTP 200 | 正常走 DispatcherServlet，响应可被 `CryptoFilter` 捕获并加密 |
| `server/src/main/java/com/example/permission/modules/auth/controller/AuthController.java:37-62` | `/auth/login` POST JSON、`/auth/logout` 无 body、`/auth/captcha` GET、`/auth/me` GET | 登录/验证码仍走加密信封；`logout` 等无 body 的 POST 需要支持“仅头部签名、空 body” |
| `server/src/main/java/com/example/permission/modules/auth/service/AuthService.java` | 登录校验限流/验证码/锁定/BCrypt/JWT/Redis 会话 | 不改业务语义；解密发生在 Controller 之前，`@OperLog` 仍能拿到脱敏前的 DTO 并脱敏 password 字段 |
| `server/src/main/resources/application.yml` | 已有 JWT、验证码、限流、Redis、Jackson、multipart 配置 | 新增 `crypto.*` 配置；当前 `spring.servlet.multipart` 存在，但项目暂无文件上传接口 |
| `server/pom.xml` | JDK 8、Spring Boot 2.7.18；无国密依赖 | 新增 BouncyCastle；注意 JDK 8 兼容版本 |

### 2.2 前端请求链路

| 文件 | 现状 | 对加密改造的影响 |
|---|---|---|
| `web/src/utils/request.js:6-68` | Axios `baseURL=/api`；请求自动加 `Authorization`/`X-Token`；响应统一解包 `R` 并处理 401/403/429 | 需在请求拦截器做握手/加密/签名，在响应拦截器先验签解密再走现有 `R` 处理；需支持加密错误码重试 |
| `web/src/store/user.js:7-59` | Token 存 localStorage，同时写 `pm_token` Cookie | `encrypt-token` 模式需停止写明文 Cookie；是否继续写 localStorage 保持现状（XSS 风险另行治理） |
| `web/src/views/login/index.vue` | 登录页先 `getCaptcha()`，再 `login()` | 无需改业务；`getCaptcha()` 首次调用会自动触发握手；验证码响应也加密 |
| `web/package.json` | Vue 3.4 + Axios 1.6，无国密库 | 新增 `sm-crypto`（SM2/SM3/SM4-CBC）；需要跨端测试向量锁定格式 |
| `web/serve.py` / Nginx | `/api` 反向代理，透传常用头 | `X-Crypto-*` 自定义头默认透传；如改为跨域直连，需在 CORS 中允许这些头 |
| `tests/test_round2.py:19-40` | Python 直接发明文 JSON 请求，从 Redis 读验证码 | 在 `off`/`optional` 下继续回归；`enforce` 下需新增国密测试脚本或切换模式 |

### 2.3 现有约束

- 后端 Java 8，不能引入要求 Java 11+ 的库；
- 前端使用 Vite 5 + 浏览器环境，没有 Node 侧加解密需求；
- 项目没有现成加密代码、没有后端单元测试；
- 业务接口全部是 JSON `R<T>`，无文件上传、无 SSE/WebSocket；
- 默认通过 `serve.py`/Nginx 同源代理，暂无跨域配置。

---

## 3. 目标、非目标与威胁模型

### 3.1 目标

- 防止被动抓包直接读取登录密码、验证码、用户/角色/配置/公告等业务数据；
- 防止报文被篡改（请求/响应完整性）；
- 防止请求重放、握手重放、过期会话继续使用；
- 支持会话级密钥、密钥轮换、强制失效；
- 保持现有 JWT 鉴权、RBAC、验证码、限流、操作日志、强制改密逻辑不变；
- 支持灰度上线和回滚，不一次性破坏现有客户端和测试脚本。

### 3.2 非目标

- 不替代 HTTPS/国密 TLS；
- 不改变密码存储（仍为 BCrypt）和 JWT 签名算法（仍为 HS256）；
- 不实现硬件密码机/KMS；
- 不加密静态资源、接口文档、健康检查；
- 不默认加密 URL 查询参数（敏感数据必须走加密 body）；
- 不覆盖未来文件上传/下载/流式接口（预留跳过/扩展点，文件场景需单独设计）。

### 3.3 威胁模型与残余风险

| 威胁 | 方案覆盖 | 说明 |
|---|---|---|
| 被动窃听 JSON 报文 | 覆盖 | SM4 加密请求/响应体 |
| 被动窃听 JWT | 覆盖（`encrypt-token=true`） | JWT 放入 `X-Crypto-Auth` 加密，不再明文发 `Authorization`/Cookie |
| 篡改请求/响应 | 覆盖 | HMAC-SM3 + 握手 SM2 签名 |
| 重放已捕获请求 | 覆盖 | 时间戳 + Redis nonce 一次性 |
| 伪造握手公钥 | 部分覆盖 | 前端固定 SM2 验签公钥；但若攻击者能篡改前端 JS，则绕过 |
| 主动 MITM 替换前端资源 | **不覆盖** | 仅应用层无法解决，必须 HTTPS/国密 TLS 或可信分发 |
| 窃取 localStorage 中 JWT | 不覆盖 | 属 XSS 防护范畴，不在本方案内 |
| Redis 被攻破 | 不覆盖 | 会话密钥存 Redis，需网络隔离、密码、最小权限；后续可加 Redis TLS/ACL |
| 大文件/流式响应 | 不覆盖 | 当前无此类接口；后续通过 `@CryptoSkip` 或分块加密扩展 |

> 建议：即使本期只做应用层国密，生产部署仍应至少启用 HTTPS；如果合规要求国密传输，再叠加国密 TLS/网关。

---

## 4. 密码学详细设计

### 4.1 算法与参数

| 项 | 规格 |
|---|---|
| 曲线 | SM2 `sm2p256v1`（GM/T 0003） |
| SM2 加密模式 | **C1C3C2**（新标准；与 BouncyCastle `SM2Engine.Mode.C1C3C2`、`sm-crypto` `cipherMode=1` 对齐） |
| SM2 密文格式 | 十六进制，含未压缩点前缀 `04`（65 字节 C1 + 32 字节 C3 + C2），前后端统一规范化 |
| SM2 签名 | `SM3withSM2`；签名格式统一为 **r||s 64 字节原始值十六进制**（128 hex），不使用 ASN.1 DER 作为传输格式 |
| SM2 公钥格式 | 未压缩点十六进制，130 字符，`04 || X(32B) || Y(32B)` |
| SM2 私钥格式 | 32 字节十六进制，64 字符 |
| SM3 | 256 位摘要；HMAC-SM3 使用 64 字节块 |
| SM4 | 128 位密钥；CBC 模式；PKCS#7 填充；每条消息随机 16 字节 IV |
| 会话主密钥 | 32 字节安全随机数（`crypto.getRandomValues`） |
| 密钥派生 | `encKey = first16(SM3(masterKey || "pm:enc:v1" || sessionId))`；`macKey = SM3(masterKey || "pm:mac:v1" || sessionId)`（UTF-8 拼接，输出 32 字节） |
| 请求 MAC | `HMAC-SM3(macKey, canonicalRequest)`，输出 32 字节十六进制 |
| 响应 MAC | `HMAC-SM3(macKey, canonicalResponse)`，输出 32 字节十六进制 |
| 时间戳 | 毫秒级 Unix 时间；允许偏差 ±300 秒（可配置） |
| Nonce | 16 字节随机数，32 位十六进制 |
| 会话 TTL | 空闲 30 分钟滑动过期，最长 8 小时（可配置） |

### 4.2 密钥层次

```text
服务端长期密钥（仅配置/环境变量）
├── SM2 加密密钥对 encKeyPair（keyId = encKeyId）
│     └── 解密客户端握手提交的 masterKey
└── SM2 签名密钥对 signKeyPair（keyId = signKeyId）
      └── 签名握手响应，前端用构建期固定公钥验签

客户端每次握手生成
└── masterKey（32 字节随机）
      ├── 用服务端 SM2 加密公钥加密后发送
      └── 与 sessionId 派生：
            ├── encKey（SM4 16 字节）
            └── macKey（HMAC-SM3 32 字节）

Redis 会话
└── crypto:session:{sessionId} -> {encKey, macKey, createdAt, expiresAt, signKeyId}
```

### 4.3 握手协议

#### 第一步：获取服务端公钥与一次性握手 ID

`GET /api/crypto/handshake`（明文，跳过加密过滤器，Security 白名单）

响应 `R<HandshakeInitVO>`：

```json
{
  "code": 200,
  "msg": "操作成功",
  "data": {
    "enabled": true,
    "mode": "enforce",
    "algorithm": "SM4-CBC-HMAC-SM3",
    "handshakeId": "32位随机hex",
    "encKeyId": "sm2-enc-v1",
    "serverPublicKey": "04xxxxxxxx...",
    "signKeyId": "sm2-sign-v1",
    "serverTime": 1760000000000,
    "expiresIn": 60,
    "encryptToken": true,
    "signature": "r||s 128位hex"
  }
}
```

签名原文（UTF-8，换行分隔）：

```text
pm-handshake-v1
{handshakeId}
{encKeyId}
{serverPublicKey}
{signKeyId}
{serverTime}
{expiresIn}
{encryptToken}
```

- 服务端生成 `handshakeId`，写入 `crypto:handshake:{handshakeId}` -> `{encKeyId, signKeyId}`，TTL 60 秒；
- 响应头设置 `Cache-Control: no-store`；
- 前端用构建期固定的 SM2 验签公钥（按 `signKeyId` 选择）验证 `signature`；验证失败中止握手，不发送任何业务请求；
- 前端按 IP 维度限流握手（服务端 `crypto.handshake-rate-limit-per-minute`，默认 30；Redis `rate:limit:crypto:{ip}`）。

#### 第二步：提交加密主密钥，建立会话

`POST /api/crypto/handshake`（明文请求，因为此时尚无会话密钥）

请求：

```json
{
  "handshakeId": "第一步返回的 id",
  "encryptedMasterKey": "SM2 C1C3C2 密文 hex",
  "clientNonce": "32位随机hex",
  "clientTime": 1760000001000
}
```

服务端处理：

1. 校验 `clientTime` 在 ±300 秒窗口；
2. 原子读取并删除 `crypto:handshake:{handshakeId}`（Lua `GET+DEL`，兼容 Redis 6.0），不存在/过期返回 `5001`；
3. 校验 `handshakeId` 对应的 `encKeyId` 是当前激活密钥；
4. 用 SM2 加密私钥解密 `encryptedMasterKey`，要求明文长度恰好 32 字节；
5. 生成 `sessionId`（32 字节随机 hex）；
6. 按 4.1 派生 `encKey`、`macKey`；
7. 写入 Redis `crypto:session:{sessionId}`，TTL 1800 秒，保存 `createdAt/expiresAt/signKeyId`；
8. 返回签名后的会话信息。

响应 `R<HandshakeVO>`：

```json
{
  "code": 200,
  "msg": "操作成功",
  "data": {
    "sessionId": "32字节随机hex",
    "serverTime": 1760000001000,
    "expiresIn": 1800,
    "encryptToken": true,
    "signature": "r||s 128位hex"
  }
}
```

签名原文：

```text
pm-session-v1
{sessionId}
{serverTime}
{expiresIn}
{encryptToken}
```

前端验签通过后，仅在 **内存** 保存 `{sessionId, encKey, macKey, expiresAt, encryptToken}`；不写 localStorage/sessionStorage。

> 握手错误统一返回明文 `R`（HTTP 400），前端识别 `code=5001..` 后处理；不尝试用尚未建立的会话加密。

### 4.4 业务请求格式

请求头（所有加密请求，包括 GET 和无 body 的 POST/DELETE）：

| 头 | 必填 | 说明 |
|---|---|---|
| `X-Crypto-Version` | 是 | 固定 `1` |
| `X-Crypto-Session` | 是 | `sessionId` |
| `X-Crypto-Timestamp` | 是 | 毫秒时间戳 |
| `X-Crypto-Nonce` | 是 | 16 字节随机 hex，同一会话内不可重复 |
| `X-Crypto-Sign` | 是 | 请求 HMAC-SM3 hex |
| `X-Crypto-Alg` | 是 | `SM4-CBC-HMAC-SM3` |
| `X-Crypto-Auth` | 登录后且 `encryptToken=true` | `base64(IV(16B) || SM4-CBC(encKey, JWT))`，替代明文 `Authorization` |
| `Content-Type` | 有 body 时 | `application/json`（加密信封本身是 JSON） |

有 body 的请求（POST/PUT/PATCH/DELETE 且原业务有 JSON body）：

```json
{
  "iv": "base64(16字节随机IV)",
  "ciphertext": "base64(SM4-CBC(encKey, 原JSON UTF-8字节))"
}
```

无 body 的请求（GET、无 body 的 POST/DELETE）：不发送 body，`iv`/`ciphertext` 视为空字符串参与签名。

请求签名原文（UTF-8，换行分隔，字段为空保留空行）：

```text
pm-request-v1
{METHOD}                 // 如 GET / POST / PUT / DELETE
{requestPath}            // 含 context-path，如 /api/system/users
{rawQueryString}         // 实际发送的原始 query string，无则为空；不排序、不重编码
{sessionId}
{timestamp}
{nonce}
{ivBase64}               // 无 body 为空
{SM3(ciphertextBytes)hex} // 无 body 为 SM3(空字节) 的 hex
{SM3(authCiphertext)hex}  // 无 X-Crypto-Auth 时为空
```

> `rawQueryString` 前端通过 `axios.getUri(config)` 取得实际发送的 URL 后截取 `?` 之后部分，保证与后端 `request.getQueryString()` 完全一致；避免自定义排序/编码差异导致验签失败。

请求处理顺序（服务端）：

1. 读取并校验 `X-Crypto-*` 头格式与长度；
2. 取 `sessionId` 对应 Redis 会话，校验未过期、未超过最大生命周期；不存在返回 `5002`；
3. 校验 `timestamp` 与服务器时间差 ≤ 300 秒，否则 `5003`；
4. 解析 JSON 信封（有 body 时），限制请求体大小（默认 2MB），否则 `5008`；
5. 校验 `iv` 长度 16 字节、`ciphertext` 可 base64 解码；
6. 计算并**常量时间比较**请求 HMAC，失败返回 `5005`；
7. 校验 `nonce`：Redis `SET crypto:nonce:{sessionId}:{nonce} 1 NX EX 600`，已存在返回 `5004`；
8. 若存在 `X-Crypto-Auth`，用 `encKey` SM4 解密得到 JWT，写入 request attribute `crypto.authToken`；解密失败返回 `5006`；
9. 用 `encKey` 解密 body，校验明文是合法 JSON（不在此处做业务校验），用解密后的 JSON 字节包装 `HttpServletRequest`，并设置 `Content-Type: application/json`；
10. 放行到 `JwtAuthenticationFilter` 与 Controller；
11. 刷新会话 TTL（滑动 30 分钟；超过 8 小时返回 `5002`）。

### 4.5 业务响应格式

响应头：

| 头 | 说明 |
|---|---|
| `X-Crypto-Version` | `1` |
| `X-Crypto-Session` | 当前 `sessionId` |
| `X-Crypto-Timestamp` | 响应毫秒时间戳 |
| `X-Crypto-Nonce` | 响应随机 nonce（16 字节 hex） |
| `X-Crypto-Sign` | 响应 HMAC-SM3 hex |
| `X-Crypto-Alg` | `SM4-CBC-HMAC-SM3` |

响应 body：

```json
{
  "iv": "base64(16字节随机IV)",
  "ciphertext": "base64(SM4-CBC(encKey, 原R JSON UTF-8字节))"
}
```

响应签名原文：

```text
pm-response-v1
{HTTP_STATUS}            // 如 200 / 401 / 403 / 400
{sessionId}
{timestamp}
{nonce}
{ivBase64}
{SM3(ciphertextBytes)hex}
```

- 每次响应使用新的随机 IV 和新的 nonce，不复用请求 IV；
- 前端校验时间戳偏差、HMAC 和响应 nonce 去重（内存 LRU/Map，保留 10 分钟）；
- 空响应体（204/无内容）不加密，返回空 body 并带 `X-Crypto-Session` 可选头；当前项目接口均有 `R` body；
- 响应状态码保持原语义（200/400/401/403 等），加密只改变 body 表示。

### 4.6 Token 加密

- 触发条件：握手响应 `encryptToken=true`（对应后端 `crypto.encrypt-token=true`，`enforce` 模式默认开启）；
- 前端请求拦截器：
  - 登录后不设置 `Authorization`、`X-Token`，也不再写 `pm_token` Cookie；
  - 将 JWT 用 `encKey` + 随机 IV 做 SM4-CBC，格式 `base64(IV || ciphertext)` 放入 `X-Crypto-Auth`；
  - 请求 HMAC 覆盖 `X-Crypto-Auth` 的 SM3，防篡改；
- 后端 `CryptoFilter` 解密 `X-Crypto-Auth`，将明文 Token 放入 request attribute；
- `JwtAuthenticationFilter` 优先读取该 attribute，再兼容原有 `Authorization → X-Token → Cookie → _t`；
- `mode=enforce` 且 `encrypt-token=true` 时，可配置 `crypto.allow-plaintext-token=false`：对携带明文 Token 头/Cookie/`_t` 的业务请求拒绝，防止旧客户端降级；`optional` 模式保持兼容；
- 登录、验证码、握手接口不需要 Token。

> 说明：Token 加密不改变 JWT 的签发/校验与 Redis 会话逻辑；只是把 Bearer Token 的传输载体从明文头改为加密头。

### 4.7 防重放与时间

- 请求时间戳窗口 ±300 秒；服务器需保证 NTP/时钟同步；
- 请求 nonce 在 HMAC 验证通过后才写入 Redis，避免未认证请求污染 nonce 存储；
- `crypto:nonce:{sessionId}:{nonce}` TTL 600 秒（大于 2 倍时间窗口）；
- 握手 `handshakeId` 一次性消费，TTL 60 秒；
- 响应 nonce 由前端内存去重；服务端不存响应 nonce，避免额外写入。

### 4.8 加密错误码

| code | 名称 | 触发 | 前端行为 |
|---|---|---|---|
| 5001 | `CRYPTO_HANDSHAKE_INVALID` | 握手 ID 无效/过期/密文非法/签名公钥不匹配 | 重新握手一次；仍失败提示刷新 |
| 5002 | `CRYPTO_SESSION_EXPIRED` | 会话不存在/过期/超过最大生命周期 | 清会话密钥、重新握手并重试原请求一次 |
| 5003 | `CRYPTO_TIMESTAMP_INVALID` | 时间戳超窗 | 校时提示；可重新握手一次 |
| 5004 | `CRYPTO_REPLAY` | nonce 重复 | 不重试，提示请求重复/刷新 |
| 5005 | `CRYPTO_SIGN_INVALID` | HMAC 不匹配 | 不重试，提示安全校验失败 |
| 5006 | `CRYPTO_DECRYPT_FAILED` | SM4 解密/JSON 解析/Token 解密失败 | 不重试，提示安全校验失败 |
| 5007 | `CRYPTO_UNSUPPORTED_ALG` | 算法/版本不支持 | 提示客户端版本过旧 |
| 5008 | `CRYPTO_PAYLOAD_TOO_LARGE` | 密文超过上限 | 提示请求过大 |
| 5009 | `CRYPTO_TOKEN_REQUIRED` | `enforce` 下缺少加密 Token（可选严格模式） | 清会话重新登录 |

错误响应约定：

- 加密过滤器在会话建立前/验签失败时返回**明文** `R.fail(code, msg)`，HTTP 400（5008 用 413）；
- 会话有效但业务返回 401/403 时，由 `CryptoFilter` 捕获安全处理器响应并**加密**返回；
- 不使用 HTTP 401 表示 `5002`，避免现有前端 `handleUnauthorized()` 误清登录态；前端按 body `code` 区分。

---

## 5. 后端改造设计

### 5.1 依赖与配置

#### `server/pom.xml`

新增（JDK 8 兼容）：

```xml
<dependency>
    <groupId>org.bouncycastle</groupId>
    <artifactId>bcprov-jdk18on</artifactId>
    <version>1.78.1</version>
</dependency>
```

> 实施时若内网仓库只有 `bcprov-jdk15on`，需确认可用版本并评估安全公告；优先 `bcprov-jdk18on` 1.78.1+。

#### `server/src/main/resources/application.yml`

新增配置（不写任何真实私钥）：

```yaml
crypto:
  enabled: ${CRYPTO_ENABLED:true}
  mode: ${CRYPTO_MODE:optional}          # off | optional | enforce
  algorithm: SM4-CBC-HMAC-SM3
  encrypt-token: ${CRYPTO_ENCRYPT_TOKEN:false}  # enforce 环境设为 true
  allow-plaintext-token: ${CRYPTO_ALLOW_PLAINTEXT_TOKEN:true}
  session-ttl-seconds: 1800
  session-max-lifetime-seconds: 28800
  timestamp-skew-seconds: 300
  nonce-ttl-seconds: 600
  handshake-ttl-seconds: 60
  handshake-rate-limit-per-minute: 30
  max-body-size: 2MB
  exclude-paths:
    - /crypto/**
    - /doc.html
    - /webjars/**
    - /swagger-resources/**
    - /v3/api-docs/**
    - /v2/api-docs/**
    - /swagger-ui/**
    - /favicon.ico
    - /error
  sm2:
    enc-key-id: ${CRYPTO_SM2_ENC_KEY_ID:sm2-enc-v1}
    enc-public-key: ${CRYPTO_SM2_ENC_PUBLIC_KEY:}
    enc-private-key: ${CRYPTO_SM2_ENC_PRIVATE_KEY:}
    sign-key-id: ${CRYPTO_SM2_SIGN_KEY_ID:sm2-sign-v1}
    sign-public-key: ${CRYPTO_SM2_SIGN_PUBLIC_KEY:}
    sign-private-key: ${CRYPTO_SM2_SIGN_PRIVATE_KEY:}
```

启动校验（`CryptoProperties` + `@PostConstruct`/`InitializingBean`）：

- `mode=enforce` 或 `enabled=true` 且需要握手时，四个密钥值不能为空；
- 校验公钥为 130 位 `04` 开头 hex、私钥 64 位 hex；
- 用私钥推导公钥，必须与配置公钥一致；
- 失败时 `enforce` 直接抛异常阻止启动；`off`/`optional` 记录错误并降级为明文模式（需明确告警）。

### 5.2 新增包与类

新增包：`com.example.permission.security.crypto`

| 文件 | 职责 |
|---|---|
| `CryptoProperties.java` | 绑定 `crypto.*` 配置；模式枚举 `off/optional/enforce`；密钥与超时参数 |
| `CryptoConstants.java` | 头名称、算法标识、请求属性名、Redis Key 前缀、错误码、canonical 标签 |
| `Sm2CryptoService.java` | BouncyCastle Provider 初始化；SM2 加密/解密（C1C3C2）；SM2 签名/验签（`SM3withSM2`，r\|\|s 格式）；公钥推导/格式校验 |
| `Sm3Kdf.java` | `deriveKeys(masterKey, sessionId)`、`hmacSm3`、`sm3Hex`、常量时间比较 |
| `Sm4CryptoService.java` | SM4/CBC/PKCS7 加解密；每次调用创建独立 `Cipher`，线程安全 |
| `CryptoSession.java` | 会话对象：`sessionId/encKey/macKey/createdAt/expiresAt/signKeyId` |
| `CryptoSessionService.java` | Redis 会话存取/滑动续期/删除；握手 ID 一次性消费；nonce `SET NX EX`；使用 `StringRedisTemplate` + Jackson |
| `CryptoEnvelope.java` | 请求/响应信封 `{iv, ciphertext}`（可加校验方法） |
| `CryptoContext.java` | 请求级上下文：`sessionId/session/requestNonce/authToken`，存 request attribute |
| `CryptoFilter.java` | 核心过滤器：识别、验签、解密、包装请求、捕获响应并加密；错误写出 |
| `CryptoRequestWrapper.java` | 包装解密后的 JSON body，重写 `getInputStream/getReader/getContentLength/getContentType` 等 |
| `CryptoHandshakeController.java` | `GET/POST /crypto/handshake`，限流、握手、签名 |
| `CryptoHandshakeVO.java` / `CryptoHandshakeRequest.java` | 握手响应/请求 DTO |
| `CryptoErrorCode.java` | 错误码枚举 |
| `CryptoKeyGenerator.java`（`tool` 子包，非 Web Bean） | 开发/运维生成 SM2 密钥对并打印 hex，不参与运行时 |

### 5.3 `CryptoFilter` 处理流程

注册方式：**不要**给 `CryptoFilter` 加 `@Component` 后直接暴露为 Servlet Filter，避免像现有 `JwtAuthenticationFilter` 一样被 Spring Boot 自动注册而重复执行。由 `SecurityConfig` 通过依赖注入构造并加入安全过滤链：

```java
.addFilterBefore(cryptoFilter, JwtAuthenticationFilter.class)
```

顺序说明：`CryptoFilter` 在 `JwtAuthenticationFilter` 之前，先解密 body/Token 并包裹响应；之后 JWT 认证、授权、Controller、安全错误处理器都处于其包裹范围内。

处理逻辑：

```text
1. 若 crypto.enabled=false 或 mode=off：直接 chain.doFilter，不处理。
2. 若 OPTIONS 或路径匹配 exclude-paths（去掉 context-path 后匹配）：直接放行。
3. 判断是否携带任何 X-Crypto-* 头：
   - mode=optional 且完全未携带：按明文请求放行，响应不加密；
   - mode=enforce 且未携带：写明文 R.fail(5002/5001) 并返回；
   - 携带了部分但格式非法：写明文 R.fail(5001) 并返回。
4. 校验头格式、时间戳、会话（session 不存在/超时 -> 5002）。
5. 解析 body 信封（有 body 时），校验大小/IV/base64，校验 HMAC（失败 -> 5005）。
6. 校验请求 nonce SET NX（失败 -> 5004）；成功后才继续。
7. 若存在 X-Crypto-Auth：SM4 解密 JWT，写入 request attribute；失败 -> 5006。
8. 若 body 非空：SM4 解密并校验为 JSON，包装 CryptoRequestWrapper；设置 Content-Type=application/json。
9. 构造 ContentCachingResponseWrapper 包裹 response，放入 CryptoContext，调用 chain.doFilter。
10. finally/返回后：
    - 若 CryptoContext 存在且响应 body 非空、响应类型为 JSON、未标记跳过：
      * 读取缓存 body；
      * 用新 IV + 新 nonce 加密；
      * 计算响应 HMAC；
      * 设置 X-Crypto-* 响应头、Content-Type=application/json、Content-Length；
      * 将加密信封 JSON 写到原始 response（不要 copy 原明文 body）。
    - 若响应为空/非 JSON/已提交流式响应：跳过加密，避免破坏。
11. 任何过滤器层异常：清理 ThreadLocal/上下文，按 4.8 写明文错误。
```

关键实现细节：

- 请求大小限制：读取前检查 `Content-Length` 与 `crypto.max-body-size`；流式读取时使用有上限的 `InputStream`，防止内存 DoS；
- `CryptoRequestWrapper` 需覆盖 `getContentLength()`、`getContentLengthLong()`、`getContentType()`、`getHeader("Content-Length")`、`getHeader("Content-Type")`，否则 Spring/Jackson 可能读取原长度或类型；
- `ContentCachingResponseWrapper` 对 `RestAuthenticationEntryPoint`/`RestAccessDeniedHandler` 的 `getWriter().write(...)` 同样有效；写回后必须设置新的 `Content-Length`，避免截断；
- 过滤器不记录明文 body、密钥、Token、IV 与明文密码；只记录 sessionId 摘要/错误码；
- 使用 `ThreadLocal` 仅保存当前请求上下文，`finally` 必须清理；优先使用 request attribute，减少 ThreadLocal 泄漏风险；
- `mode=optional` 明文请求不生成加密响应；前端按响应是否带 `X-Crypto-Session`/信封判断。

### 5.4 安全配置与 JWT 过滤器改动

#### `SecurityConfig.java`

- `WHITE_LIST` 增加 `"/crypto/**"`；
- 注入 `CryptoFilter`，在 `addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)` 之前加：
  ```java
  .addFilterBefore(cryptoFilter, JwtAuthenticationFilter.class)
  ```
- 如担心 `CryptoFilter` 被自动注册：在 `SecurityConfig` 中通过 `new CryptoFilter(...)` 构造（不加 `@Component`），或提供 `FilterRegistrationBean<CryptoFilter>` 并 `setEnabled(false)`；
- 保持 `anyRequest().authenticated()` 不变；`/auth/login`、`/auth/captcha` 仍为白名单，但 `CryptoFilter` 在 `enforce` 下仍要求加密会话（白名单只表示不需要 JWT，不表示跳过应用层加密）。

#### `JwtAuthenticationFilter.java`

- 在 `resolveCandidates` 最前面加入：
  ```java
  String cryptoToken = (String) request.getAttribute(CryptoConstants.ATTR_AUTH_TOKEN);
  addCandidate(candidates, cryptoToken, false);
  ```
- 其余候选来源保留，保证 `mode=off/optional` 兼容；
- 不改变 Redis 会话校验和 `SecurityContext` 逻辑；
- 若启用严格模式，可在 `CryptoFilter` 中拒绝明文 Token 头（配置 `crypto.allow-plaintext-token=false`），而不改 JWT 过滤器主体。

### 5.5 Redis Key 设计

在 `common/constant/CacheKeys.java` 增加常量（或在 `CryptoConstants` 定义并引用）：

| Key | 类型 | 内容 | TTL |
|---|---|---|---|
| `crypto:session:{sessionId}` | String(JSON) | `CryptoSession`（encKey/macKey/createdAt/expiresAt/signKeyId） | 1800 秒滑动 |
| `crypto:handshake:{handshakeId}` | String(JSON) | `{encKeyId, signKeyId}` | 60 秒，一次性消费 |
| `crypto:nonce:{sessionId}:{nonce}` | String `"1"` | 请求防重放 | 600 秒 |
| `rate:limit:crypto:{ip}` | String(int) | 握手限流 | 60 秒 |

实现注意：

- 握手 ID 使用 Lua `GET + DEL` 或 `GETDEL`（需确认 Redis 版本；项目 README 要求 Redis 6/7，为兼容 6.0 用 Lua）；
- 会话滑动续期：每次成功请求 `EXPIRE` 1800 秒；同时检查 `createdAt`，超过 8 小时直接删除并返回 `5002`；
- 会话 JSON 使用现有 `RedisTemplate`/`ObjectMapper` 序列化；`encKey/macKey` 以 hex 存储；不存明文 JWT；
- Redis 不可用时：`enforce` 返回 `5002`（不能建立安全会话），`optional` 允许明文降级并告警；`off` 不依赖。

### 5.6 握手接口与限流

`CryptoHandshakeController`：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/crypto/handshake` | 生成 `handshakeId`、返回服务端公钥与签名 |
| POST | `/crypto/handshake` | 校验并消费 `handshakeId`、解密主密钥、创建会话、返回签名会话信息 |

- 两个接口都在 `SecurityConfig` 白名单；
- 按 IP 调用 `RateLimitService` 新增 `checkCrypto(ip, limit)`，使用 `rate:limit:crypto:{ip}`，默认 30 次/分钟；超限返回现有 `429`；
- 响应 `Cache-Control: no-store`；
- 不记录 `encryptedMasterKey` 明文（密文可记录长度）；错误只返回通用码，避免 oracle。

### 5.7 日志与监控

- `CryptoFilter` 记录：`sessionId` 前 8 位、错误码、耗时、路径（不记录 body/Token/密钥）；
- 新增指标（可选）：握手次数、解密失败次数、重放拒绝次数、会话过期次数、加密耗时；
- 操作日志切面 `OperLogAspect` 看到的仍是解密后的 Controller 参数，password 字段继续被脱敏；无需改切面，但需确认 `CryptoRequestWrapper` 不影响 `@RequestBody` 解析；
- 生产环境关闭/保护 Knife4j，避免文档暴露内部接口；文档路径在 `exclude-paths` 中不加密。

---

## 6. 前端改造设计

### 6.1 依赖

`web/package.json` 新增：

```json
"sm-crypto": "^0.3.13"
```

> 锁定版本并提交 `pnpm-lock.yaml`；`sm-crypto` 提供 SM2/SM3/SM4-CBC，不提供 HMAC-SM3，需在前端用其 `sm3` 实现 HMAC-SM3 封装。若后续确认可用支持 SM4-GCM 的可信库，可在协议版本 v2 升级为 AEAD，本方案 v1 固定 SM4-CBC + HMAC-SM3。

### 6.2 新增文件

| 文件 | 职责 |
|---|---|
| `web/src/utils/crypto.js` | 低层封装：hex/base64/UTF-8 转换、SM2 加密/验签、SM3/HMAC-SM3、SM4-CBC、KDF、canonical string、随机数 |
| `web/src/utils/cryptoSession.js` | 握手单飞（single-flight）、会话内存存储、过期判断、`invalidateSession`、响应 nonce 去重 |
| `web/src/api/crypto.js` | `getHandshakeInit()`、`submitHandshake()`，使用不加密的 `rawRequest` |
| `web/src/config/crypto.js` | 读取 `VITE_CRYPTO_SIGN_KEYS`（JSON 映射 `signKeyId -> publicKey`）等构建期配置 |
| `web/.env.development` / `web/.env.production` | 仅放公开的验签公钥与 keyId；绝不放私钥 |

### 6.3 `request.js` 改造

创建两个 Axios 实例：

1. **`rawRequest`**：用于 `/crypto/handshake` 握手，无加密拦截器，仅解包 `R` 和处理网络错误；避免握手请求递归触发握手；
2. **`request`**：现有业务实例，保留 `baseURL=/api`、timeout 15000，新增异步请求拦截器与响应解密。

请求拦截器流程：

```text
1. 若 config.skipCrypto 或 crypto 状态为 off：
   - 保留现有 Token 头逻辑（Authorization/X-Token），直接发送。
2. 若 mode=optional 且握手返回 enabled=false：
   - 走明文兼容分支。
3. 调用 cryptoSession.ensureSession()（单飞 Promise，避免并发重复握手）：
   - GET /crypto/handshake -> 验签 -> 生成 masterKey -> SM2 加密
   - POST /crypto/handshake -> 验签 -> 保存 session 到内存
4. 若 session 已过期（expiresAt <= now + 30s）：先重新握手。
5. 保存原始 config.data 到 config._rawData，便于 5002 重试时重新加密。
6. 生成请求 nonce、时间戳、IV；若有 body：
   - JSON.stringify(config.data) -> UTF-8 bytes -> SM4-CBC -> base64
   - config.data = { iv, ciphertext }
7. 若 userStore.token 且 session.encryptToken：
   - SM4-CBC 加密 JWT -> base64(IV || ciphertext) -> X-Crypto-Auth
   - 不设置 Authorization/X-Token
   否则保持原 Authorization/X-Token 逻辑。
8. 计算 canonicalRequest（使用 axios.getUri(config) 得到实际路径与 raw query），
   计算 HMAC-SM3，设置 X-Crypto-* 头。
```

响应拦截器流程：

```text
1. 判断响应是否为加密信封（存在 X-Crypto-Session 且 data 含 iv/ciphertext）：
   - 校验响应头 timestamp 在 ±300s；
   - 校验响应 nonce 未在内存缓存中出现（去重）；
   - 计算 canonicalResponse（HTTP status + headers + SM3(ciphertext)）并验 HMAC；
   - SM4 解密 -> JSON.parse -> 原 R 对象。
   否则按明文 R 处理（mode=off/optional 或握手/过滤器错误）。
2. 若 R.code 为加密错误码：
   - 5002/5001/5003：若未重试，invalidateSession() -> ensureSession(true) -> 用 _rawData 重新加密并重试一次；
   - 5004/5005/5006/5007/5008/5009：直接报错，不重试，避免死循环。
3. 再走现有逻辑：200 返回 data；401 clearSession + 跳登录；403/429 提示；其他错误提示。
4. HTTP 错误分支同样先尝试解密 error.response.data，再按状态码处理；
   避免 HTTP 401 加密响应被当成网络错误。
```

重试细节：

- 在 `config._cryptoRetried` 标记最多重试一次；
- 重试时从 `config._rawData` 还原 body，使用新 session 重新加密、重新签名；
- 若重试仍返回 5002，停止并提示“安全会话已失效，请刷新页面”；
- 不因加密错误调用 `handleUnauthorized`（除非解密后 `R.code=401`）。

### 6.4 Token 存储与 Cookie

修改 `web/src/store/user.js`：

- 增加 `tokenEncryptionEnabled` 状态（由握手响应 `encryptToken` 设置）；
- `setToken`：仍保存 localStorage（保持现有行为）；当 `tokenEncryptionEnabled=true` 时**不写** `pm_token` Cookie，并清理已有 Cookie；
- `clearSession`：清理 Cookie、token、用户信息，并调用 `cryptoSession.invalidateSession()`；
- 请求拦截器在加密 Token 模式下不再设置 `Authorization`/`X-Token`；仅在 `mode=off/optional` 明文兼容或 `encryptToken=false` 时保留原逻辑。

> 若后续启用 HTTPS，可将 Token 改为 `Secure; HttpOnly; SameSite=Strict` Cookie，并配置 `crypto.encrypt-token=false`；本方案不改变现有登录态模型。

### 6.5 握手公钥固定（Pinning）

- 前端构建期通过 `VITE_CRYPTO_SIGN_KEYS` 注入公开的 SM2 验签公钥集合，例如：
  ```json
  {"sm2-sign-v1":"04xxxx..."}
  ```
- 握手响应携带 `signKeyId`，前端选择对应公钥验签；
- 未配置或 keyId 不匹配时：
  - 生产构建：启动/首次请求失败，提示“安全配置缺失”，不降级明文；
  - 开发环境：允许通过 `VITE_CRYPTO_ALLOW_UNPINNED=true` 临时跳过验签并打印明显警告（仅本地调试）；
- 公钥不是秘密，可放前端构建产物；**私钥永远只在后端配置**。

### 6.6 登录与页面影响

- `views/login/index.vue` 不需要改业务逻辑；`getCaptcha()` 首次调用触发握手，验证码响应被解密后仍是原 `CaptchaVO`；
- 登录请求/响应自动加解密；`needChangePwd`、强制改密、`/auth/me`、动态路由逻辑不变；
- 401/403 由解密后的 `R.code` 或 HTTP 状态处理，现有跳转逻辑保持；
- `logout()` 无 body 的 POST 仍可发送（只带头部签名），服务端按空 body 处理；
- `v-permission`、菜单/权限/公告抽屉无需改动。

---

## 7. 密钥与配置管理（仅配置文件）

### 7.1 密钥格式

- SM2 加密密钥对：`encKeyId`、`encPublicKey`（130 hex，`04` 开头）、`encPrivateKey`（64 hex）；
- SM2 签名密钥对：`signKeyId`、`signPublicKey`、`signPrivateKey`；
- 加密与签名使用**不同密钥对**，避免密钥用途混用；
- 公钥可放配置；私钥只允许通过环境变量或权限 `600` 的外部配置文件注入，禁止提交 Git、禁止打印到日志。

### 7.2 生成方式

新增 `CryptoKeyGenerator`（`security/crypto/tool`，main 方法，不注册 Bean）：

```bash
cd server
mvn -q -DskipTests compile
java -cp "target/classes:$(mvn -q dependency:build-classpath -Dmdep.outputFile=/dev/stdout)" \
  com.example.permission.security.crypto.tool.CryptoKeyGenerator
```

输出两组密钥的 keyId/公钥/私钥 hex，以及用于前端 `VITE_CRYPTO_SIGN_KEYS` 的签名公钥 JSON。也可由运维使用 BouncyCastle/国密工具生成，只要满足格式与曲线要求。

### 7.3 环境变量/外部配置

推荐生产使用外部 `application-prod.yml`（文件权限 600）或环境变量注入：

```bash
export CRYPTO_MODE=enforce
export CRYPTO_ENCRYPT_TOKEN=true
export CRYPTO_ALLOW_PLAINTEXT_TOKEN=false
export CRYPTO_SM2_ENC_KEY_ID=sm2-enc-2026-01
export CRYPTO_SM2_ENC_PUBLIC_KEY=04...
export CRYPTO_SM2_ENC_PRIVATE_KEY=...
export CRYPTO_SM2_SIGN_KEY_ID=sm2-sign-2026-01
export CRYPTO_SM2_SIGN_PUBLIC_KEY=04...
export CRYPTO_SM2_SIGN_PRIVATE_KEY=...
```

前端构建：

```bash
export VITE_CRYPTO_SIGN_KEYS='{"sm2-sign-2026-01":"04..."}'
pnpm build
```

### 7.4 多实例与轮换

- 多实例后端必须使用**同一套** SM2 密钥和同一 Redis，否则握手与后续请求可能落到不同实例导致解密失败；会话密钥在 Redis 中，不要求会话粘滞；
- 密钥轮换：
  1. 生成新 keyId 密钥对，更新后端配置与前端 `VITE_CRYPTO_SIGN_KEYS` 并重新构建前端；
  2. 旧会话已保存会话密钥，不受影响；旧握手 ID 60 秒内过期；
  3. 建议在维护窗口或通过旧密钥短暂并行（本期先单套密钥，轮换时安排短暂窗口）；
  4. 私钥泄露时：立即更换 enc/sign 密钥、删除所有 `crypto:session:*`、强制用户重新登录/握手，并清理 `login:token:*` 会话。
- 仅配置文件无法做到密钥不落盘；需通过文件权限、部署系统密钥管理、禁止日志输出控制风险。

---

## 8. 迁移与发布策略

### 8.1 阶段

| 阶段 | 后端 | 前端 | 验证 |
|---|---|---|---|
| 0. 开发/单测 | `crypto.mode=off` 或 `optional`，补齐类与单测 | 新增 crypto 工具，但请求拦截器可 `skipCrypto` | 算法向量、握手单测 |
| 1. 灰度 | `mode=optional`，配置密钥；白名单 `/crypto/**` | 发布支持加密的前端；旧前端仍可明文 | 新前端全流程加密；旧脚本 `test_round2.py` 仍通过 |
| 2. 强制 | `mode=enforce`、`encrypt-token=true`、`allow-plaintext-token=false` | 只发送加密 Token 与加密 body | 安全负向测试、浏览器 E2E、性能回归 |
| 3. 回滚 | 切回 `mode=optional`（保留 `/crypto/**` 与前端兼容） | 前端可回退旧版本 | 业务可用性确认 |

### 8.2 兼容性

- `mode=optional`：无 `X-Crypto-*` 头按明文处理；有头则严格校验；兼容现有 `tests/test_round2.py`、旧前端、Swagger/curl；
- `mode=off`：完全不处理，等同于当前行为；
- `mode=enforce`：除 `exclude-paths` 外所有 `/api/**` 必须加密；`/auth/login`、`/auth/captcha` 虽在 Security 白名单，仍需加密会话；
- 旧前端在 `enforce` 下会失败，因此必须先发布前端再切强制；
- `tests/test_round2.py` 在 `off/optional` 下保持原样；`enforce` 下使用新增 `tests/test_crypto.py` 或临时切 `optional`。

### 8.3 配置默认值

- 仓库默认 `mode: optional`，避免本地启动/现有脚本直接不可用；
- 生产部署模板/文档明确 `CRYPTO_MODE=enforce`；
- `enabled=false` 时等价 `off`，但仍校验/忽略密钥配置；`enforce` 且 `enabled=false` 视为配置冲突，启动失败。

---

## 9. 验证与验收

### 9.1 后端单元测试

新增 `server/src/test/java/com/example/permission/security/crypto/`：

| 测试 | 覆盖 |
|---|---|
| `Sm2CryptoServiceTest` | 固定密钥加解密往返；C1C3C2 密文格式；签名/验签；公钥私钥匹配校验；错误密文失败 |
| `Sm3KdfTest` | SM3 已知向量；HMAC-SM3 已知向量；KDF 输出长度与标签隔离；常量时间比较 |
| `Sm4CryptoServiceTest` | SM4-CBC/PKCS7 已知向量；不同 IV 密文不同；错误密钥/篡改密文解密失败 |
| `CryptoCanonicalTest` | 请求/响应 canonical string 精确拼装；空 body、空 query、含 query、含 `X-Crypto-Auth` 场景 |
| `CryptoSessionServiceTest` | 会话创建/读取/滑动续期/最大生命周期；握手 ID 一次性消费；nonce 重复拒绝（可用 Mockito 或嵌入式 Redis） |
| `CryptoFilterTest` | `off/optional/enforce`；缺失/非法头；篡改 HMAC；重放；时间戳超窗；错误响应加密/明文；请求 wrapper 正确传递 JSON |

### 9.2 跨端契约测试

- 在 `web/tests/crypto.contract.test.mjs`（或 `web/scripts`）使用 `sm-crypto` 与后端生成的固定向量互验：
  - SM2 公钥加密 -> Java 解密；
  - Java SM2 签名 -> JS 验签；
  - JS SM4-CBC 加密 -> Java 解密；
  - Java SM4-CBC 加密 -> JS 解密；
  - HMAC-SM3/KDF 输出一致；
  - 握手签名、请求/响应 canonical string 一致。
- 在 `web/package.json` 增加 `"test:crypto": "node tests/crypto.contract.test.mjs"`；
- 这是防止 SM2 C1C3C2/签名 r||s/SM4 填充/编码差异导致线上失败的关键。

### 9.3 接口/E2E 验证

新增 `tests/test_crypto.py`（Python，使用 `gmssl` 或调用 Node 脚本；需在文档中说明 `pip install gmssl`）：

1. `GET /crypto/handshake` 验签成功，`POST /crypto/handshake` 建立会话；
2. 加密登录（含验证码）成功，返回 token；
3. 加密 `/auth/me`、用户列表、角色分配、公告未读等接口成功；
4. 篡改请求 ciphertext/headers -> `5005`；
5. 重复使用同一 nonce -> `5004`；
6. 超时时间戳 -> `5003`；
7. 删除 Redis 会话后请求 -> `5002`，前端/测试重新握手后成功；
8. 握手 ID 二次使用 -> `5001`；
9. 错误密码仍返回 `1001`（在加密响应内），验证码错误仍 `1003`；
10. 旧 `tests/test_round2.py` 在 `mode=optional` 下仍全部通过。

### 9.4 浏览器手工验收

使用 `CRYPTO_MODE=enforce` 启动后端与前端，浏览器验证：

- [ ] 打开登录页，Network 中先出现 `/api/crypto/handshake`，验证码/登录请求体为 `{iv,ciphertext}`，响应体为加密信封；
- [ ] 登录成功进入首页，`/auth/me` 返回的菜单/权限正确，侧边栏与动态路由正常；
- [ ] 用户新增/编辑/删除、角色授权、重置密码、强制改密弹窗、公告已读、在线用户强退均正常；
- [ ] 登录后请求头无明文 `Authorization`/`X-Token`，Cookie 中无 `pm_token`，存在 `X-Crypto-Auth`；
- [ ] 手动删除 Redis `crypto:session:{sid}` 后点击页面操作，前端自动重新握手并重试一次成功；
- [ ] 退出登录、Token 过期、无权限 403、限流 429 的提示与现有行为一致；
- [ ] 关闭浏览器/刷新页面后重新握手成功，不残留旧会话密钥；
- [ ] 生产构建 `pnpm build` 后由 `serve.py`/Nginx 托管同样通过（检查 `X-Crypto-*` 头透传）。

### 9.5 性能与回归

- 使用同一环境对比 `mode=off` 与 `mode=enforce` 的登录、用户列表、保存操作 p95 延迟与吞吐；SM2 仅在握手出现，确认单请求无 SM2；
- 检查 2MB 上限、超限返回 5008；
- 检查操作日志、登录日志仍正常落库，且日志中不出现明文密码/Token/密钥；
- 检查 Redis Key TTL、内存增长与过期清理。

---

## 10. 实施步骤与文件清单

按顺序实施，每步可独立验证：

1. **后端密码学基础**
   - 修改 `server/pom.xml` 增加 BouncyCastle；
   - 新增 `security/crypto/CryptoProperties.java`、`CryptoConstants.java`、`CryptoErrorCode.java`、`Sm2CryptoService.java`、`Sm3Kdf.java`、`Sm4CryptoService.java`、`CryptoEnvelope.java`、`CryptoContext.java`；
   - 新增 `CryptoKeyGenerator.java`（tool）；
   - 新增单元测试与跨端固定向量。
2. **会话与握手**
   - 修改 `common/constant/CacheKeys.java` 增加 `crypto:*`、`rate:limit:crypto:*`；
   - 新增 `CryptoSession.java`、`CryptoSessionService.java`、`CryptoHandshakeController.java`、握手 DTO；
   - 修改 `RateLimitService` 增加 `checkCrypto`（或通用 `check` 重载）。
3. **过滤器与安全链**
   - 新增 `CryptoFilter.java`、`CryptoRequestWrapper.java`；
   - 修改 `SecurityConfig.java` 白名单与过滤链顺序；
   - 修改 `JwtAuthenticationFilter.java` 优先读取 `crypto.authToken`；
   - 确认不重复注册 `CryptoFilter`。
4. **配置与启动校验**
   - 修改 `application.yml` 增加 `crypto.*`；
   - 启动校验密钥/模式；`enforce` 缺密钥快速失败；
   - 更新 `start-all.sh` / `boot.sh` 说明（不自动生成生产密钥；可通过环境变量透传）。
5. **前端**
   - 修改 `web/package.json` 增加 `sm-crypto` 并更新 lockfile；
   - 新增 `web/src/utils/crypto.js`、`cryptoSession.js`、`api/crypto.js`、`config/crypto.js`；
   - 修改 `web/src/utils/request.js` 接入加密/解密/重试；
   - 修改 `web/src/store/user.js` 控制 Cookie/Token 发送；
   - 新增 `.env.*` 示例（仅公钥/开关）。
6. **测试**
   - 新增 `tests/test_crypto.py` 与 `web/tests/crypto.contract.test.mjs`；
   - 保持 `tests/test_round2.py` 在 `off/optional` 回归；
   - 浏览器 E2E 验证 `enforce`。
7. **文档**
   - 更新 `README.md` 启动/配置/密钥生成/模式说明；
   - 更新 `docs/code-wiki/` 的 `01/02/04/05/06/07`，新增 `docs/code-wiki/08-国密接口加密方案.md`；
   - 更新部署检查清单：`CRYPTO_MODE=enforce`、`CRYPTO_ENCRYPT_TOKEN=true`、密钥注入、Redis 安全、HTTPS 建议。

---

## 11. 关键风险与实施注意

1. **无 TLS 的主动 MITM 风险不可完全消除**：前端固定验签公钥只能防止未篡改前端时的握手公钥替换；能改 JS 的攻击者可绕过。生产强烈建议至少 HTTPS；若需合规，叠加国密 TLS/网关。
2. **JWT 明文泄露风险已处理但需严格模式**：`enforce` 下必须设置 `encrypt-token=true` 且前端不发明文 `Authorization`/Cookie；`optional` 阶段仍可能明文，不能当作最终安全状态。
3. **`JwtAuthenticationFilter` 现有 `@Component` 自动注册问题**：新增 `CryptoFilter` 不要重复注册；实施时确认安全链中 `CryptoFilter` 只执行一次，并检查现有 JWT 过滤器是否也被 Servlet 容器重复注册（如需要，单独加 `FilterRegistrationBean` 禁用自动注册，避免影响行为）。
4. **SM2/SM4 跨端格式差异**：C1C3C2、`04` 前缀、签名 r||s/DER、PKCS#7、base64 换行等必须用固定向量锁定；不要只做“同库自洽”测试。
5. **`sm-crypto` 供应链与实现审计**：锁定版本、保留 lockfile；上线前用已知国密测试向量验证；如安全要求高，评估替换为通过认证的密码模块/WASM 库。
6. **Redis 会话密钥保护**：会话密钥明文存 Redis；需 Redis 密码、网络隔离、禁用公网暴露；如需更高等级，后续引入 KMS/加密存储。
7. **性能**：SM4-CBC+HMAC 对每请求有两次加解密/哈希和 base64 33% 膨胀；当前后台数据量小可接受；大列表/导出接口需评估并考虑分页/跳过策略。
8. **文件与流式接口**：当前无上传/下载/SSE；未来新增时必须用 `@CryptoSkip`/路径排除或设计分块加密，不能直接套用 JSON 信封导致内存/流式破坏。
9. **查询参数明文**：`GET` 的筛选、分页、ID 参数不加密；不得将密码、Token、敏感个人信息放入 URL；如需全 URL 加密，应改为加密 body 的 POST 查询协议（会破坏 REST 语义，本期不做）。
10. **错误响应一致性**：`RestAuthenticationEntryPoint`/`RestAccessDeniedHandler` 直接写响应，必须由 `CryptoFilter` 包裹；实施时用 MockMvc 验证 401/403 响应也符合加密/明文约定。
11. **日志脱敏**：新增过滤器/握手代码不得打印密钥、Token、明文 body；现有 `OperLogAspect` 已对 password/pwd/secret/token 脱敏，保持。
12. **配置默认值**：仓库默认 `optional` 是为了不破坏本地与旧测试；生产必须显式 `enforce`，部署文档和启动脚本需明确提示，防止误用明文上线。
