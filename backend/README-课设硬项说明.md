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
| 日志+SQL | 控制台有 Controller/Service 日志 + MyBatis SQL |
| OSS | `POST /api/upload`（未配 OSS 时落本地 `uploads/`） |
| Spring AI | `GET /api/notes/{id}/ai-summary` 返回结构化摘要/标签/图谱提示 |

## 演示账号

- 管理员：`admin / 123456`
- 学生：`alice / 123456`
