# 云帆版本站 · 软件版本管理与依赖分发平台

> 小学期课程项目 · 基于 Spring Boot 3 + Vue 3 的纯网页软件版本管理与依赖分发平台。
> 项目按版本迭代开发，**每一版代码都提交并推送到 GitHub**，用 tag 标记版本。

仓库地址：<https://github.com/Mister107465/software-version-platform>

## 一、项目定位

参考 HMCL 管理软件版本、依赖与实例配置的思路，做成一个**纯网页平台**：

- 做：软件/版本发布与分发、依赖包管理与依赖解析、用户与角色权限、云端实例配置、启动预检与启动编排、日志上传与诊断。
- 不做：浏览器内安装软件、读写用户本机目录、需要本机权限的一键安装/启动器。
- 模块四里的“启动”定义为：**启动预检 → 生成启动清单/参数 → 导出启动命令模板或脚本，交给外部启动器执行**。平台本身不执行本机进程。

## 二、当前版本与迭代路线

**当前版本：v1.0.0（五大版本全部完成）**。单人开发，按下列版本逐步交付；每一版都有独立提交、tag 与 GitHub Release。

| 版本 | 主题 | 主要内容 |
|---|---|---|
| v0.1.0 ✅ | 项目基座与用户权限 | Spring Boot + Vue 脚手架、JWT 登录、RBAC、用户/角色/审计管理、H2/MySQL 配置、前端布局与后台页面 |
| v0.2.0 ✅ | 版本管理与依赖分发基础 | 软件/版本状态机、文件上传与哈希、审核发布、依赖包/版本/文件、传递依赖维护、分发源、下载票据 |
| v0.3.0 ✅ | 依赖解析、实例与启动编排 | 语义化版本约束解析、传递依赖与冲突检测、实例、依赖锁定、配置校验、启动预检与编排导出 |
| v0.4.0 ✅ | 日志诊断与管理后台完善 | 日志上传、规则诊断引擎、预检自动日志、统计仪表盘、演示数据完善 |
| v1.0.0 ✅ | 测试、文档与发布 | 15 项后端自动化测试、前端类型检查/构建、Headless Chrome 页面走查、Docker Compose/Nginx 部署、完整文档与演示脚本 |

详细迭代记录见 [CHANGELOG.md](CHANGELOG.md)，数据库设计见 `docs/数据库设计.md`，方案与排期见 `docs/项目方案.md`。

## 三、技术栈

| 层次 | 技术 |
|---|---|
| 后端 | JDK 17、Spring Boot 3.3.5、Spring Security 6、JWT（jjwt 0.12）、MyBatis-Plus 3.5.7、Spring Validation、springdoc-openapi |
| 数据库 | 开发/演示：H2（MySQL 兼容模式，文件库，开箱即跑）；生产：MySQL 8 |
| 文件存储 | 开发/演示：本地文件存储；生产：MinIO（S3 兼容，支持预签名 URL） |
| 前端 | Vue 3.5 + TypeScript + Vite 6 + Element Plus + Pinia + Vue Router + Axios + ECharts + markdown-it + DOMPurify |
| 部署 | Docker、Docker Compose、Nginx |
| 测试 | JUnit 5 + MockMvc + AssertJ（后端自动化测试）；vue-tsc 类型检查 + Vite 构建 + Headless Chrome 页面走查（前端） |

> 实现口径说明：为了让项目在没有 Docker/MySQL/Redis 的电脑上也能一键启动演示，开发环境默认使用内嵌 H2 与本地存储；登录刷新令牌持久化在数据库表 `sys_refresh_token` 中并支持轮换与吊销，不依赖 Redis。生产环境通过 `prod` profile 切换到 MySQL 8 + MinIO，`docker-compose.yml` 已提供完整编排。

## 四、快速开始（本地开发）

环境要求：JDK 17、Maven 3.9+（或使用仓库自带 `mvnw`）、Node.js 20+、pnpm 11+（`packageManager` 已指定 `pnpm@11.28.5`，可执行 `corepack enable` 自动激活）。

### 1. 启动后端（默认端口 8090，H2 文件库）

> 默认端口为 **8090**：部分桌面软件（如 Steam webhelper）会占用 8080，避免冲突。可用环境变量 `SERVER_PORT` 覆盖。

```bash
cd backend
mvn spring-boot:run
# 或者：./mvnw spring-boot:run（Windows: mvnw.cmd spring-boot:run）
```

首次启动会自动建表并初始化权限、内置角色与演示账号。数据文件在 `backend/data/`（已忽略，不提交）。

- 接口文档（Swagger UI）：<http://127.0.0.1:8090/swagger-ui.html>
- OpenAPI JSON：<http://127.0.0.1:8090/v3/api-docs>
- H2 控制台：<http://127.0.0.1:8090/h2-console>（JDBC URL 见 `application-dev.yml`，用户名 `sa`，密码为空）

### 2. 启动前端（默认端口 5173，已代理 `/api` 到 8090）

```bash
cd frontend
pnpm install
pnpm dev
```

打开 <http://127.0.0.1:5173>。

### 3. Docker Compose 一键部署（MySQL 8 + MinIO + 后端 + Nginx）

需要本机已安装 Docker 与 Docker Compose v2：

```bash
cd deploy
cp .env.example .env        # Windows PowerShell: Copy-Item .env.example .env
docker compose up -d --build
```

启动完成后打开 <http://127.0.0.1:8088>（Nginx 前端，API 反向代理到后端容器 8090）。MySQL 首次启动执行 `deploy/mysql/init.sql`；MinIO 控制台 <http://127.0.0.1:9001>（默认 minioadmin/minioadmin）。

> 说明：`deploy/.env` 默认 `APP_SEED_DEMO=true`，会初始化演示账号与示例数据，方便课程验收；正式上线请修改数据库/MinIO 密码与 `APP_JWT_SECRET`、`APP_TICKET_SECRET`，并把 `APP_SEED_DEMO` 设为 `false`（关闭后需自行初始化管理员账号，本项目当前未提供生产管理员引导脚本）。本开发机没有 Docker，编排文件未在本机实际运行，已在测试报告"已知限制"中注明。

### 4. 演示账号与示例数据（仅开发/演示环境初始化）

| 账号 | 初始密码 | 角色 | 说明 |
|---|---|---|---|
| `admin` | `Admin@123456` | 超级管理员 | 全部权限 |
| `publisher` | `Publisher@123` | 发布者 | 维护版本/依赖草稿并提交审核 |
| `reviewer` | `Reviewer@123` | 审核员 | 审核发布、查看概览与审计 |
| `user` | `User@123456` | 普通用户 | 创建实例、启动编排、上传日志 |

普通用户也可以在登录页自行注册。生产环境请设置 `APP_SEED_DEMO=false` 并修改默认管理员密码。

首次启动自动写入的演示数据：6 个依赖包（`jvm-runtime`、`core-lib`、`ui-kit`、`world-edit`、`legacy-bridge`、`audio-pack`）、2 个软件（`dream-client` 幻境客户端、`note-flow` 轻记）、5 个版本（草稿/待审核/已发布）、2 个分发源、1 条不兼容规则（`world-edit 0.5.* × audio-pack 1.*`）、以及 **25 条仅用于演示趋势/排行的示例下载历史**（仅当下载记录表为空时生成，见 `DemoDataInitializer`）。演示日志样例在 [docs/示例日志](docs/示例日志/)。

## 五、目录结构

```text
软件版本管理与依赖分发平台/
├── backend/                 Spring Boot 3 后端
│   ├── src/main/java/com/example/versionplatform/
│   │   ├── common/          统一响应、分页、异常处理
│   │   ├── config/          安全、MyBatis-Plus、属性、初始化数据
│   │   ├── security/        JWT、认证过滤器、权限工具
│   │   ├── auth/            登录注册、个人中心
│   │   ├── system/          用户、角色、权限、审计
│   │   ├── software/        软件与版本管理
│   │   ├── distribution/    依赖包、依赖关系、解析器、分发
│   │   ├── instance/        实例、配置、启动编排
│   │   └── log/             日志上传与规则诊断
│   ├── src/main/resources/db/schema.sql
│   └── src/test/            测试
├── frontend/                Vue 3 + TypeScript 前端
│   └── src/{api,layouts,router,stores,styles,types,utils,views}
├── deploy/                  Docker Compose、Nginx、MySQL 初始化脚本
│   ├── docker-compose.yml   MySQL 8.4 + MinIO + 后端 + Nginx 编排
│   ├── mysql/init.sql       MySQL 8 初始化脚本
│   └── .env.example         环境变量样例
├── docs/                    项目方案、数据库、接口、测试与演示文档
├── CHANGELOG.md             每一版的改动记录
└── README.md
```

## 六、版本管理与 Git 工作流（单人）

- 分支：`main` 始终保持可运行；每个版本完成后打 tag（`v0.1.0`、`v0.2.0` …）。
- 每次提交信息遵循 `feat(vX.Y.Z): 主题` / `fix(...)` / `docs(...)`。
- 每一版推送 `main` 与 tags，并在 GitHub 创建对应的 Release，附本版说明与验证结果。
- 不提交：`target/`、`data/`、`node_modules/`、`dist/`、本地产物与密钥。
- 已发布版本：`v0.1.0`（基座与权限）、`v0.2.0`（版本与依赖分发基础）、`v0.3.0`（解析/实例/启动编排）、`v0.4.0`（日志诊断与概览）、`v1.0.0`（测试/文档/部署）。每个 tag 对应 GitHub Release。
- 自动化测试：`cd backend && mvn test`（15 项全部通过，详见 [测试报告](docs/测试报告.md)）。

## 七、文档索引

- [项目方案（含单人排期与每版 Git 交付约定）](docs/项目方案.md)
- [数据库设计](docs/数据库设计.md)
- [接口说明](docs/接口说明.md)
- [测试报告](docs/测试报告.md)
- [演示脚本](docs/演示脚本.md)
- [CHANGELOG](CHANGELOG.md)
