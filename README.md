# NoteAI · 智能知识笔记

软工综合实践完整项目：**Vue 3 前端 + Spring Boot 3 后端** 前后端分离知识笔记系统。

涵盖笔记广场、两级分类、Markdown 写作、点赞收藏、AI 智能体、知识图谱、RBAC 权限，以及管理员审核 / 用户管理 / 日志中心 / 数据看板。

## 在线演示

| 项目 | 链接 |
|------|------|
| 在线演示站 | https://cc224717.github.io/note-ai/ |
| 代码仓库 | https://github.com/Cc224717/note-ai |

GitHub Pages 为**前端在线演示**（内置演示数据，无需启动后端）：

1. 打开演示站，进入登录页  
2. 点击 **「学生演示进入」** 或 **「管理员演示进入」**  
3. 也可手动登录：
   - 学生：`alice` / `123456`
   - 管理员：`admin` / `123456`

> 在线演示可浏览主要页面；真正写库、上传、大模型对话请按下方「本地运行」启动完整前后端。

## 功能一览

### 学生端
- 笔记广场：搜索、学科 / 细分筛选、分页
- 我的笔记：草稿 / 待审 / 已发布等状态
- Markdown 编辑与发布
- 点赞、收藏、浏览量
- 两级分类管理（学科 → 细分）
- 知识图谱可视化
- AI 智能体对话（检索增强 / 流式输出）

### 管理端
- 用户管理（启用 / 禁用、重置密码）
- 内容审核（通过 / 驳回 / 下架）
- 操作日志中心（检索、统计、导出）
- 数据看板（趋势、分布、热门笔记）

## 技术栈

| 层级 | 技术 |
|------|------|
| 前端 | Vue 3、Vite、TypeScript、Vue Router、Pinia、Element Plus、Vditor、ECharts、D3、Axios |
| 后端 | Java 17、Spring Boot 3、MyBatis、MySQL、Redis、Spring AI、Swagger (OpenAPI 3) |
| 部署 | GitHub Pages（前端静态演示）+ 本地 Spring Boot |

## 仓库结构

```
note-ai/
├── backend/                 # Spring Boot 后端（完整 API）
│   ├── pom.xml
│   ├── sql/                 # 建表、演示数据、升级脚本
│   └── src/main/java/       # 认证、笔记、分类、图谱、智能体、管理端、日志
├── src/                     # Vue 3 前端
│   ├── api/                 # 接口封装
│   ├── views/               # 学生端 / 管理端页面
│   ├── components/          # 通用组件（含 AI 助手）
│   └── utils/               # 请求封装 + 在线演示 mock
├── docs/                    # 课设文档（技术选型 / 库表 / API / 需求 / 答辩）
├── scripts/                 # 启动停止与文档脚本
├── .github/workflows/       # GitHub Pages 自动部署
├── 一键启动.bat
├── 一键停止.bat
└── README.md
```

## 课程文档

| 文档 | 路径 |
|------|------|
| 技术选型 | [docs/技术选型.md](docs/技术选型.md) |
| 数据库设计 + ER 图 | [docs/数据库设计.md](docs/数据库设计.md) |
| API 接口文档 | [docs/API接口文档.md](docs/API接口文档.md) |
| 需求分析文档 | [docs/需求分析文档.md](docs/需求分析文档.md) |
| 答辩说明 | [docs/答辩说明-五项要求.md](docs/答辩说明-五项要求.md) |
| Word 版文档 | [docs/word/](docs/word/) |

## 本地运行（完整功能）

### 1. 后端（端口 8080）

用 IntelliJ IDEA 打开 `backend/`：

1. MySQL 执行 `backend/sql/init.sql`（可按需再执行 seed / upgrade 脚本）
2. 按需修改 `backend/src/main/resources/application.yml`（数据库、Redis、大模型等）
3. 运行 `NoteAiApplication`

说明：
- [`backend/README-IDEA打开说明.md`](backend/README-IDEA打开说明.md)
- [`backend/README-课设硬项说明.md`](backend/README-课设硬项说明.md)

### 2. 前端（端口 5173）

```bash
npm install
npm run dev
```

或双击根目录 `一键启动.bat` / `一键停止.bat`。

| 地址 | 说明 |
|------|------|
| http://localhost:5173 | 前端 |
| http://localhost:8080/api/health | 后端健康检查 |
| http://localhost:8080/swagger-ui.html | Swagger 文档 |

**本地演示账号**：`admin / 123456`（管理员），`alice / 123456`（学生）

## 说明

- 本仓库包含**完整前后端与课设文档**，不是只有静态页。
- GitHub Pages 仅托管前端构建产物，用于在线展示；业务数据在演示模式下由前端模拟。
- 提交作业 / 答辩请以本仓库代码 + 本地跑通为准。
