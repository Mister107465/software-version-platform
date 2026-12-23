# CHANGELOG

所有版本按时间倒序记录；每个版本对应一个 Git tag 与 GitHub Release。

## v0.1.0 · 项目基座与用户权限（2026-12-23）

### 新增
- 后端 Spring Boot 3.3.5 工程：统一响应 `ApiResponse`、分页 `PageResult`、业务异常与全局异常处理、MyBatis-Plus 分页/乐观锁插件。
- 安全认证：注册、登录、刷新令牌轮换、退出、当前用户；Access Token + 数据库持久化 Refresh Token；BCrypt 密码；停用账号即失效；修改密码吊销全部会话。
- RBAC：用户-角色-权限多对多；内置 ADMIN/PUBLISHER/REVIEWER/USER 角色与 12 个权限点；`@PreAuthorize` 接口鉴权 + 数据归属校验工具。
- 管理端接口：用户分页/启停/分配角色、角色与权限维护、审计日志查询。
- 审计：登录成功/失败、注册、改密、角色变更、用户启停等关键操作留痕。
- 初始化：H2(MySQL 模式) 初始化脚本、幂等数据初始化（权限点、角色、演示账号）；`prod` profile 指向 MySQL；`test` profile 内存库。
- 前端：Vue 3 + TS + Vite + Element Plus + Pinia + Router；前台布局（首页、登录、注册、个人中心）、管理后台布局（概览、用户管理、角色权限、审计日志）；请求拦截器自动刷新令牌；路由守卫按登录态与权限控制。
- 项目文档：README、项目方案、数据库设计初稿。

### 验证
- 后端 `mvn -DskipTests package` 编译打包通过；启动后 `/auth/login`、`/auth/me` 冒烟通过；未登录访问管理接口返回 401。
- 前端 `pnpm run type-check` 0 错误，`pnpm run build` 成功。

### 回滚
- 本版为首次提交，回滚即 `git checkout v0.1.0`；无历史数据迁移。

