# NoteAI · 智能知识笔记

基于 **Vue 3 + Spring Boot 3 + MyBatis + MySQL + Redis** 的前后端分离知识笔记系统：笔记广场、两级分类（学科/细分）、Markdown 编辑、AI 智能体与结构化摘要、知识图谱与 RBAC 权限管理。

## 在线预览

- 在线演示：https://cc224717.github.io/note-ai/
- 代码仓库：https://github.com/Cc224717/note-ai

> GitHub Pages 为**在线演示站**（无真实后端）。打开后可直接：
>
> - 点 **「学生演示进入」** / **「管理员演示进入」**
> - 或使用账号 `alice / 123456`（学生）、`admin / 123456`（管理员）
>
> 即可进入页面浏览笔记广场、详情、分类、知识图谱与管理端。完整读写、数据库与真实 AI 请在本地启动前后端。

## 课程文档

| 文档 | 路径 |
|------|------|
| 技术选型 | [docs/技术选型.md](docs/技术选型.md) |
| 数据库设计 + ER 图 | [docs/数据库设计.md](docs/数据库设计.md) |
| API 接口文档 | [docs/API接口文档.md](docs/API接口文档.md) |
| 需求分析文档 | [docs/需求分析文档.md](docs/需求分析文档.md) |

## 本地运行

### 1. 启动后端（Spring Boot，端口 8080）

使用 IntelliJ IDEA 打开 **`backend/`** 目录（Maven Spring Boot 工程），详细步骤见 [`backend/README-IDEA打开说明.md`](backend/README-IDEA打开说明.md) 与 [`backend/README-课设硬项说明.md`](backend/README-课设硬项说明.md)：

1. MySQL 执行 `backend/sql/init.sql`
2. 修改 `backend/src/main/resources/application.yml` 中的数据库密码（如需 Redis/OSS/大模型可同步配置）
3. 运行 `NoteAiApplication`（端口 `8080`）

### 2. 启动前端（Vite，端口 5173）

在项目根目录执行：

```bash
npm install
npm run dev
```

也可双击根目录 `一键启动.bat` / `一键停止.bat`（若本机已配置 Maven 会自动拉起后端，否则启动前端并提示用 IDEA 运行后端）。

- 前端地址：http://localhost:5173
- 后端健康检查：http://localhost:8080/api/health
- Swagger 接口文档：http://localhost:8080/swagger-ui.html
- **演示账号**：管理员 `admin / 123456`，学生 `alice / 123456`

## 目录结构

```
├── backend/              # Spring Boot 3 + MyBatis + MySQL + Redis 后端
│   ├── pom.xml
│   ├── sql/init.sql
│   └── src/
├── src/                  # Vue 3 前端
├── docs/                 # 课程设计文档与图片
├── scripts/              # 启动/停止脚本与文档转换脚本
├── 一键启动.bat
└── 一键停止.bat
```

## 技术栈

- **前端**：Vue 3 / Vue Router / Pinia / Element Plus / Vditor / ECharts / D3 / Axios
- **后端**：Java 17 / Spring Boot 3 / MyBatis / MySQL / Redis / Spring AI / Swagger (OpenAPI 3)
