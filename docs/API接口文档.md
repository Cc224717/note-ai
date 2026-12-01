# NoteAI 前后端 API 接口文档

**Base URL**：`http://localhost:3001/api`  
前端开发通过 Vite 代理访问：`/api/*` → `http://localhost:3001/api/*`

## 统一响应格式

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

- `code = 0`：成功  
- `code = 401`：未登录 / Token 失效  
- 其他非 0：业务失败，`message` 为原因  

需要登录的接口在请求头携带：

```http
Authorization: Bearer <token>
```

---

## 1. 健康检查

### `GET /health`

**响应 data 示例**

```json
{ "status": "up", "users": 6, "notes": 24, "categories": 30 }
```

---

## 2. 认证模块 `/auth`

### 2.1 登录 `POST /auth/login`

**请求体**

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| username | string | 是 | 账号 |
| password | string | 是 | 密码 |

**响应 data**

```json
{
  "token": "...",
  "userInfo": {
    "id": "u-alice",
    "username": "alice",
    "nickname": "Alice",
    "avatar": "https://...",
    "role": "student"
  }
}
```

### 2.2 注册 `POST /auth/register`

| 字段 | 类型 | 必填 |
|------|------|------|
| username | string | 是（≥3） |
| password | string | 是（≥6） |
| nickname | string | 否 |

响应结构同登录。

**演示账号**：`admin/123456`，`alice/123456`

---

## 3. 分类模块 `/categories`（笔记分类）

### 3.1 扁平列表 `GET /categories`

**响应 data**：`NoteCategory[]`

```json
[
  {
    "id": "sub-cs",
    "name": "计算机",
    "description": "...",
    "color": "#1677ff",
    "parentId": null,
    "noteCount": 6,
    "createdAt": "..."
  },
  {
    "id": "top-cs-ds",
    "name": "数据结构",
    "parentId": "sub-cs",
    "noteCount": 2,
    "color": "#1677ff",
    "description": "...",
    "createdAt": "..."
  }
]
```

- `parentId === null`：一级**学科**
- `parentId !== null`：该学科下的**细分主题**

### 3.2 树形结构 `GET /categories/tree`

学科节点带 `children` 数组。

### 3.3 新建 / 更新 `POST /categories`（需登录）

| 字段 | 说明 |
|------|------|
| id | 有则更新，无则新建 |
| name | 名称 |
| description | 描述 |
| color | 颜色 |
| parentId | 空=学科；学科 id=细分 |

### 3.4 确保细分存在 `POST /categories/ensure-topic`（需登录）

编辑器快速新建细分：

```json
{ "subjectId": "sub-cs", "topicName": "编译原理" }
```

### 3.5 删除 `DELETE /categories/:id`（需登录）

规则：有子细分或仍有笔记时禁止删除。

---

## 4. 笔记模块 `/notes`

### 4.1 列表 `GET /notes`

| Query | 说明 |
|-------|------|
| page / pageSize | 分页 |
| keyword | 关键词 |
| subject | 学科名筛选 |
| topic | 细分名筛选 |
| mine | `1`=仅当前用户（需登录） |

**响应 data**

```json
{
  "list": [ /* NoteItem */ ],
  "total": 24,
  "page": 1,
  "pageSize": 12
}
```

### 4.2 详情 `GET /notes/:id`

### 4.3 保存 / 发布 `POST /notes`（需登录）

```json
{
  "id": "可选，更新时传",
  "title": "标题",
  "subject": "计算机",
  "topic": "数据结构",
  "tags": ["链表"],
  "isPublic": true,
  "content": "# markdown",
  "status": "published"
}
```

### 4.4 AI 摘要 `GET /notes/:id/ai-summary`

```json
{ "summary": "这篇笔记……" }
```

---

## 5. 智能体模块 `/agent`（笔记知识副驾驶）

> 基于个人笔记库的检索增强（RAG）对话智能体：先检索当前笔记与公开相关笔记，再交由大模型生成；大模型不可用或调用异常时自动降级为本地规则回答，保证演示链路可用。

### 5.1 对话 `POST /agent/chat`（非流式，兼容保留）

匿名可访问，内部仅检索 `status=published` 且公开的笔记（待审核 / 草稿 / 私有笔记不进入回答来源）。

**请求体**

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| message | string | 是 | 用户问题 |
| noteId | string | 否 | 当前浏览的笔记 ID，用于携带笔记上下文 |
| sessionId | string | 否 | 会话 ID；不传则后端生成并在响应中回传，后续请求带回以保留多轮记忆 |
| mode | string | 否 | 回答模式：`chat` 问答（默认）、`outline` 复习提纲、`quiz` 练习题；不传按消息意图识别 |

**响应 data**

```json
{
  "reply": "## 关于《数据结构入门：线性表与链表（#1）》\n……",
  "sources": [
    {
      "id": "note-1",
      "title": "数据结构入门：线性表与链表（#1）",
      "subject": "计算机",
      "topic": "数据结构",
      "summary": "梳理线性表与链表的基本操作。"
    }
  ],
  "sessionId": "576a7e744ed042ad",
  "source": "fallback"
}
```

| 字段 | 说明 |
|------|------|
| reply | 智能体回答（Markdown） |
| sources | 回答引用的笔记来源，前端渲染为可点击卡片，点击跳转 `/note/:id` |
| sessionId | 会话标识，前端存入本地并在下次请求带回 |
| source | `spring-ai`：走大模型生成；`fallback`：本地规则降级（无 Key / 断网 / 模型异常） |

### 5.2 流式对话 `POST /agent/chat/stream`（SSE 逐段推送）

请求体同 5.1。响应为 `text/event-stream`，事件类型：

| 事件 | data 内容 | 说明 |
|------|-----------|------|
| `meta` | `{ sources, sessionId, mode }` | 首条事件，回传引用来源、会话 ID 与回答模式 |
| `message` | `{ delta, sessionId, source }` | 增量文本片段，前端逐段追加渲染 |
| `done` | `{ sessionId }` | 回答结束 |

**回答模式**

| mode | 用途 | 生成要点 |
|------|------|----------|
| `chat` | 普通问答 | 基于检索资料归纳总结、推荐相似笔记与关联概念 |
| `outline` | 复习提纲 | 按「核心概念 → 关键要点 → 典型应用 → 易错点」分层，末尾给复习建议 |
| `quiz` | 练习题 | 3~5 道单项选择题，题干 + 4 选项 + 参考答案与解析 |

**检索与编排说明**

- 上下文：优先携带 `noteId` 对应笔记的标题、学科主题、摘要、标签与正文片段；
- 召回：对用户问题做二字词（bigram）匹配标题 / 摘要 / 学科 / 主题 / 标签，按命中权重排序取前 5 篇；
- 记忆：最近 10 条对话存 Redis，Redis 不可用时降级为内存会话；
- 工具封装：`AgentTools` 提供检索、详情、关联笔记三类数据能力，后续可平滑替换为 Spring AI Function Calling；
- 图谱联动：前端点击知识图谱节点，通过 `agent:ask` 全局事件唤起助手，以概念名发起问答。

---

## 6. 前端对接位置

| 前端文件 | 对应接口 |
|----------|----------|
| `src/api/auth.ts` | `/auth/login` `/auth/register` |
| `src/api/category.ts` | `/categories*` |
| `src/api/note.ts` | `/notes*` |
| `src/api/agent.ts` | `/agent/chat`、`/agent/chat/stream`（SSE 流式） |
| `src/components/AiAgent.vue` | 智能体悬浮球、对话抽屉、流式渲染、提纲/出题快捷入口、来源卡片跳转 |
| `src/views/graph/index.vue` | 图谱节点点击，经 `agent:ask` 事件唤起助手解释概念 |
| `src/utils/request.ts` | Axios 实例、Token、统一错误处理 |
