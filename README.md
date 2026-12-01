# NoteAI · 智能知识笔记

基于 **Vue 3 + Express + SQLite** 的前后端分离知识笔记系统：笔记广场、两级分类（学科/细分）、Markdown 编辑、AI Copilot、知识图谱与 RBAC。

## 在线预览

- 网页预览：https://lisiyi25.github.io/note-ai/
- 代码仓库：https://github.com/lisiyi25/note-ai

> GitHub Pages 为前端静态演示；完整能力（真实数据库 / API）请用本地一键启动。

## 课程文档（可直接交）

| 文档 | 路径 |
|------|------|
| 技术选型 | [docs/技术选型.md](docs/技术选型.md) |
| 数据库设计 + ER 图 | [docs/数据库设计.md](docs/数据库设计.md) |
| API 接口文档 | [docs/API接口文档.md](docs/API接口文档.md) |

## 本地运行

### 方式 A：IntelliJ IDEA 打开后端（推荐，课程规范）

打开目录：**`backend/`**（Maven Spring Boot 工程，结构同 big-event）

详细步骤见：[`backend/README-IDEA打开说明.md`](backend/README-IDEA打开说明.md)

1. MySQL 执行 `backend/sql/init.sql`
2. 改 `backend/src/main/resources/application.yml` 里的数据库密码
3. 运行 `NoteAiApplication`
4. 前端：在项目根目录 `npm run dev`（已代理到 `http://localhost:8080`）

### 方式 B：一键脚本（旧 Node 演示后端，端口 3001）

| 操作 | 文件 |
|------|------|
| 启动 | `一键启动.bat` |
| 停止 | `一键停止.bat` |

> 若用 IDEA 的 Spring Boot（8080），请把 `vite.config.ts` 代理保持为 8080（当前已是）。

- 前端：http://localhost:5173  
- Spring 后端：http://localhost:8080/api/health  
- **演示账号**：`admin / 123456`，`alice / 123456`

## 功能对照（老师要求）

1. **笔记分类**：侧栏「笔记分类」；学科 → 细分两级；广场/编辑器按分类筛选与选择  
2. **技术选型**：见 `docs/技术选型.md`  
3. **数据库**：SQLite，`server/data/noteai.db`，表结构见数据库文档  
4. **前后端 API**：Express REST，前端 Axios 对接，见接口文档  
5. **ER 图**：见 `docs/数据库设计.md` 中的 Mermaid ER 图（可用 Typora / VS Code / GitHub 预览）

## 目录结构

```
├── docs/                 # 选型 / 数据库 / API 文档
├── server/               # Express + SQLite 后端
│   ├── src/
│   └── data/             # noteai.db（启动后生成）
├── src/                  # Vue 前端
├── scripts/              # 一键启动/停止脚本
├── 一键启动.bat
└── 一键停止.bat
```

## 技术栈

- 前端：Vue 3 / Vue Router / Pinia / Element Plus / Vditor / ECharts / Axios
- 后端：Node.js / Express / better-sqlite3
