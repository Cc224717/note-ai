# NoteAI 后端 · 课设 60 分硬项落地说明

主后端目录：`backend/`（Spring Boot 3 + MyBatis + MySQL）

## 包级结构（第 1 条）

```
com.noteai
├── admin/          # 管理员包
│   ├── controller/ # /api/admin/**
│   └── service/
├── user/           # 普通用户包
│   ├── controller/ # /api/notes|/auth|/categories|/upload
│   └── service/
├── common/         # Result、@RequireRole、异常
├── interceptor/    # 登录拦截 + 角色鉴权切面
├── mapper/ entity/ config/ utils/
```

- 角色：`admin` / `student`
- `@RequireRole` + AOP 对请求做授权检查

## 启动前准备

1. MySQL 执行 `sql/init.sql`
2. 启动 Redis（默认 `localhost:6379`）——用于热门笔记浏览榜
3. （可选）配置 OSS / DashScope：
   - `aliyun.oss.enabled=true` 并填密钥
   - 环境变量 `DASHSCOPE_API_KEY`
4. IDEA 运行 `NoteAiApplication`（端口 8080）
5. 前端 `npm run dev`（已代理到 8080）

## 硬项对照

| 项 | 怎么验 |
|----|--------|
| 双角色+包级+鉴权 | 学生调 `/api/admin/**` 应 403；看 `admin`/`user` 包 |
| 双界面 | 前端 admin/* 与学生笔记页 |
| Redis | 打开笔记详情后访问 `/api/notes/hot` |
| Swagger | http://localhost:8080/swagger-ui.html |
| 日志+SQL | 控制台有 Controller/Service 日志 + MyBatis SQL；`backend/logs/` 下有分类日志文件；管理员「日志中心」可查每次操作（见下文） |
| OSS | `POST /api/upload`（未配 OSS 时落本地 `uploads/`） |
| Spring AI | `GET /api/notes/{id}/ai-summary` 返回结构化摘要/标签/图谱提示 |

## 日志模块（`com.noteai.log`）

每一次请求都会被记录，且同一次请求的所有日志共享一个 `traceId`（前端会带 `X-Trace-Id` 请求头，响应头回传）。

| 日志 | 位置 | 内容 |
|------|------|------|
| 访问日志 | `logs/access.log` | 每个请求一行：方法、路径、状态码、耗时、用户、IP、业务码、请求体（已脱敏） |
| 操作审计 | `logs/audit.log` + 表 `operation_logs` | 谁、何时、从哪个 IP、做了什么、对象 ID、入参、结果、耗时、异常堆栈 |
| SQL 日志 | `logs/sql.log` | 语句、实参、耗时、影响/返回行数；超过阈值同时进 `slow.log` |
| 安全事件 | `logs/security.log` | 登录成功/失败、登出、未登录访问、越权(403)、账号被禁用 |
| 应用日志 | `logs/app.log` | Controller/Service 入参、出参摘要、耗时、业务日志 |
| 错误日志 | `logs/error.log` | 仅 ERROR（含完整堆栈） |
| 慢日志 | `logs/slow.log` | 慢接口(1s) / 慢方法(500ms) / 慢 SQL(300ms)，阈值可配 |

- **自动采集**：所有 `@RestController` 接口由 `OperationLogAspect` 自动记录，模块取自 Swagger `@Tag`、操作名取自 `@Operation(summary)`；需要指定类型时加 `@OperationLog(type = ...)`，不想记录的加 `@OperationLog(ignore = true)`。
- **脱敏**：`password / token / secret / authorization` 等字段、`Bearer xxx`、64 位哈希一律替换为 `******`；超长字段（笔记正文）自动截断。
- **文件滚动**：按天 + 20MB 滚动，压缩归档到 `logs/archive/`，各类日志保留期见 `logback-spring.xml`；数据库日志默认保留 90 天，每天 03:30 自动清理。
- **管理端**：管理员登录后侧边栏「日志中心」——检索（用户/模块/类型/结果/IP/traceId/时间/关键字）、详情、趋势统计、导出 CSV、清理历史、在线查看/下载服务端日志文件。接口见 Swagger「管理员-日志中心」。
- **建表**：后端启动时自动 `CREATE TABLE IF NOT EXISTS operation_logs`；也可手工执行 `sql/upgrade_add_operation_logs.sql`。
- **配置**：`application.yml` 的 `noteai.log.*`（开关、阈值、保留天数、是否记录查询类操作等）。
- 数据库不可用或写库队列满时不会影响业务，`audit.log` 文件仍会保留记录。
## 演示账号

- 管理员：`admin / 123456`
- 学生：`alice / 123456`
