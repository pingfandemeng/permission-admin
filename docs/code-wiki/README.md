# 权限管理后台 Code Wiki

> 面向开发者的项目代码知识库，基于仓库当前源码整理。  
> 项目形态：前后端分离的 RBAC 权限管理后台。  
> 技术栈：Spring Boot 2.7.18（JDK 8）+ Spring Security + MyBatis-Plus + MySQL 8 + Redis + Vue 3 + Vite + Element Plus。

## 1. 项目定位

本项目实现一个可直接运行的后台权限管理系统，核心模型为 **RBAC（用户—角色—菜单/按钮权限）**：

- 用户通过角色获得菜单访问权与接口权限；
- 菜单、目录、按钮权限统一存放在 `sys_menu`，通过 `menu_type`（`M/C/F`）区分；
- 后端以 `@PreAuthorize("@ss.hasPermi('...')")` 做接口级鉴权；
- 前端依据 `/auth/me` 返回的菜单树动态注册路由，依据权限集合控制按钮显隐；
- JWT 负责无状态验签，Redis 保存会话与权限快照，支持登出、强制下线、改密失效，以及角色/授权变更后通过踢下线使权限即时生效。

项目包含两期功能：

| 阶段 | 能力 |
|---|---|
| 一期（V1） | 登录认证、图形验证码、用户/角色/菜单管理、接口鉴权、操作日志、登录日志、个人中心 |
| 二期（V2） | 密码策略与强制改密、账号锁定与解锁、在线会话与强制下线、接口限流、字典管理、参数配置、通知公告与未读、日志自动清理、登录日志独立权限 |

当前明确未实现：部门/岗位、数据权限、多租户、ABAC 策略引擎、用户导入导出（见 [README.md](../../README.md)）。

## 2. 技术栈总览

### 后端

| 类别 | 技术 / 版本 | 用途 |
|---|---|---|
| 运行时 | JDK 8 | 编译与运行 |
| 应用框架 | Spring Boot 2.7.18 | Web、自动配置、调度、异步 |
| 安全 | Spring Security 5.7（随 Boot） | 认证过滤链、方法级鉴权、BCrypt |
| ORM | MyBatis-Plus 3.5.5 | CRUD、分页插件、逻辑删除、字段自动填充 |
| 数据库 | MySQL 8 | 业务数据持久化 |
| 缓存/会话 | Redis + Lettuce | 登录会话、验证码、限流、参数缓存、在线索引 |
| Token | jjwt 0.11.5 | JWT 签发与解析（HS256） |
| 验证码 | kaptcha 0.0.9 | 图形验证码 |
| 接口文档 | Knife4j 4.5.0（OpenAPI3） | `/api/doc.html` |
| 参数校验 | spring-boot-starter-validation | DTO 字段校验 |
| AOP | spring-boot-starter-aop | 操作日志切面 |
| 工具 | Lombok | 简化样板代码 |

### 前端

| 类别 | 技术 / 版本 | 用途 |
|---|---|---|
| 框架 | Vue 3.4 + Vite 5 | SPA 构建与开发服务器 |
| UI | Element Plus 2.5 + Icons | 管理后台组件 |
| 状态 | Pinia 2.1 | 用户、权限、菜单状态 |
| 路由 | Vue Router 4.2 | 静态路由 + 登录后动态路由 |
| 请求 | Axios 1.6 | 统一请求/响应拦截 |
| 本地服务 | Python `http.server`（`web/serve.py`） | 单端口静态托管 + `/api` 反向代理 |

## 3. 仓库目录结构

```text
.
├── README.md                         # 启动指南与功能说明
├── boot.sh                           # 沙箱自启动脚本（Redis/MySQL/后端/前端入口）
├── start-all.sh                      # 一键启动脚本
├── docs/
│   ├── 设计文档.md                    # 原始技术设计文档（含历史方案）
│   └── code-wiki/                    # 本文档目录
├── server/                           # 后端 Maven 工程
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/example/permission/
│       │   ├── PermissionApplication.java
│       │   ├── common/               # 统一返回、异常、常量、基础实体
│       │   ├── config/               # Security/MyBatis/Redis/异步/验证码/文档/参数预热
│       │   ├── security/             # JWT、会话、过滤器、权限表达式、客户端信息
│       │   └── modules/
│       │       ├── auth/             # 登录、验证码、限流、在线会话
│       │       └── system/           # user/role/menu/dict/config/notice/log/profile
│       └── resources/
│           ├── application.yml
│           └── mapper/               # MenuMapper.xml / RoleMapper.xml / NoticeMapper.xml
├── web/                              # 前端 Vite 工程
│   ├── package.json
│   ├── vite.config.js
│   ├── serve.py                      # 静态托管 + /api 代理
│   └── src/
│       ├── api/                      # 按模块封装的接口函数
│       ├── components/               # ForceChangePwd.vue
│       ├── directive/                # v-permission
│       ├── layout/                   # 侧边栏、顶栏、公告抽屉
│       ├── router/                   # 静态/动态路由与守卫
│       ├── store/                    # Pinia 用户状态
│       ├── utils/                    # Axios 封装
│       └── views/                    # 登录、首页、系统管理各页面
├── sql/
│   ├── permission_admin.sql          # V1 初始化脚本（建库 + 7 张表 + 初始数据）
│   └── migrations/
│       └── V2__feature_round2.sql    # V2 增量脚本（幂等，可重复执行）
└── tests/
    └── test_round2.py                # 二期功能 API 冒烟测试
```

## 4. 文档导航

| 文档 | 内容 |
|---|---|
| [01-架构总览.md](./01-架构总览.md) | 整体架构、分层、请求链路、运行时组件、架构决策 |
| [02-后端核心与安全认证.md](./02-后端核心与安全认证.md) | 公共层、配置类、Security 过滤链、JWT/Redis 会话、登录流程、限流、验证码、在线会话、操作日志、参数缓存、定时任务 |
| [03-后端业务模块.md](./03-后端业务模块.md) | 用户、角色、菜单、字典、参数、公告、日志、个人中心模块职责与关键类/函数 |
| [04-前端架构与页面.md](./04-前端架构与页面.md) | 前端启动、路由守卫、动态路由、状态管理、请求拦截、权限指令、布局、页面与 API 映射 |
| [05-数据模型与接口清单.md](./05-数据模型与接口清单.md) | ER 关系、12 张表、Redis Key、权限点、全部 REST API、返回结构与状态码 |
| [06-运行部署与测试.md](./06-运行部署与测试.md) | 环境要求、SQL 初始化、环境变量、启动脚本、Nginx、配置项、冒烟测试与排障 |
| [07-依赖关系与扩展指南.md](./07-依赖关系与扩展指南.md) | Maven/npm 依赖、内部模块依赖图、关键调用链、扩展点与实现备注 |

## 5. 核心流程图

```mermaid
flowchart LR
    B[浏览器<br/>Vue3 + Element Plus] -->|HTTP /api| G[Vite Proxy / serve.py / Nginx]
    G --> F[Spring Security FilterChain]
    F --> J[JwtAuthenticationFilter<br/>解析 Token + 查 Redis 会话]
    J --> C[Controller<br/>@PreAuthorize]
    C --> S[Service]
    S --> M[Mapper / MyBatis-Plus]
    M --> DB[(MySQL)]
    S --> R[(Redis)]
    C -. @OperLog .-> A[OperLogAspect<br/>异步写 sys_oper_log]
    S -. 登录日志 .-> L[ClientInfoHelper<br/>异步写 sys_login_log]
```

登录与鉴权要点：

1. `GET /api/auth/captcha` 获取验证码；
2. `POST /api/auth/login` 校验限流、验证码、失败锁定、账号密码，签发 JWT，写入 Redis 会话；
3. 后续请求携带 `Authorization: Bearer <token>`（同时兼容 `X-Token`、Cookie `pm_token`、查询参数 `_t`）；
4. `JwtAuthenticationFilter` 验签并读取 `login:token:{jti}` 得到 `LoginUser`，写入 `SecurityContext`；
5. `@PreAuthorize("@ss.hasPermi('...')")` 检查权限集合，超级管理员为 `*:*:*`；
6. `GET /api/auth/me` 返回用户信息、角色、权限集合和菜单树，前端据此生成动态路由与按钮权限。

## 6. 快速开始

```bash
# 1. 初始化数据库（V1 + V2 增量）
mysql -uroot -p < sql/permission_admin.sql
mysql -uroot -p < sql/migrations/V2__feature_round2.sql

# 2. 启动 Redis
redis-server --daemonize yes

# 3. 启动后端（需 JDK 8 + Maven）
cd server
export MYSQL_PASSWORD=你的密码
export JWT_SECRET=$(openssl rand -base64 48)
mvn -DskipTests package
java -jar target/permission-admin-server.jar

# 4. 启动前端（另开终端）
cd web
pnpm install
pnpm dev
```

- 后端地址：`http://localhost:8080/api`
- 接口文档：`http://localhost:8080/api/doc.html`
- 前端开发地址：`http://localhost:5173`
- 初始账号：`admin / Admin@123`（上线前必须修改）

完整运行方式、脚本说明与配置项见 [06-运行部署与测试.md](./06-运行部署与测试.md)。

## 7. 阅读建议

- **第一次接触项目**：按 `README → 01 → 02 → 05 → 06` 顺序阅读。
- **排查登录/权限问题**：重点阅读 [02-后端核心与安全认证.md](./02-后端核心与安全认证.md) 与 [04-前端架构与页面.md](./04-前端架构与页面.md)。
- **新增业务模块**：先看 [03-后端业务模块.md](./03-后端业务模块.md) 的分层约定，再看 [07-依赖关系与扩展指南.md](./07-依赖关系与扩展指南.md) 的扩展点。
- **联调接口/核对字段**：直接查阅 [05-数据模型与接口清单.md](./05-数据模型与接口清单.md)。
