# StarUML ER 图画法对照（照着点就能画完）

把本文和 StarUML **左右分屏**：左边对照，右边画图。

总览参考图：`docs/images/noteai-er-staruml-guide.jpg`（打开对照着画）

---

## 0. StarUML 里先建图

1. 打开 StarUML → **File → New**
2. 左侧 Model Explorer 右键项目 → **Add Diagram → ER Diagram**  
   （若没有 ER Diagram：用 **Class Diagram** 也行，把每个 Class 当成实体，字段当属性）
3. 工具栏拖 **Entity**（或 Class）到画布，共拖 **5 个**

建议摆放（和老师截图习惯一致）：

```
[ users ]              [ categories ]
                [ notes ]
[ tags ]               [ note_tags ]
```

---

## 1. 五个实体框 —— 字段逐行对照

> StarUML 常见写法：`字段名: 类型`，主键前加 `+` 或勾选 PK；外键标注 `{FK}`。

### 框① `users`（用户）

```
┌─────────────────────────────┐
│           users             │
├─────────────────────────────┤
│ + id: TEXT            «PK»  │
│   username: TEXT      «UK»  │
│   password_hash: TEXT       │
│   nickname: TEXT            │
│   avatar: TEXT              │
│   role: TEXT                │
│   created_at: TEXT          │
└─────────────────────────────┘
```

| 顺序 | 字段名 | 类型 | 标记 | 说明 |
|------|--------|------|------|------|
| 1 | id | TEXT | **PK** | 主键 |
| 2 | username | TEXT | UK | 登录名，唯一 |
| 3 | password_hash | TEXT | | 密码摘要 |
| 4 | nickname | TEXT | | 昵称 |
| 5 | avatar | TEXT | | 头像 URL |
| 6 | role | TEXT | | student / admin |
| 7 | created_at | TEXT | | 创建时间 |

---

### 框② `categories`（分类：学科/细分）

```
┌─────────────────────────────┐
│         categories          │
├─────────────────────────────┤
│ + id: TEXT            «PK»  │
│   name: TEXT                │
│   description: TEXT         │
│   color: TEXT               │
│   parent_id: TEXT     «FK»  │
│   created_at: TEXT          │
└─────────────────────────────┘
```

| 顺序 | 字段名 | 类型 | 标记 | 说明 |
|------|--------|------|------|------|
| 1 | id | TEXT | **PK** | 主键 |
| 2 | name | TEXT | | 学科名或细分名 |
| 3 | description | TEXT | | 描述 |
| 4 | color | TEXT | | 颜色 |
| 5 | parent_id | TEXT | **FK→categories** | 空=学科；有值=细分 |
| 6 | created_at | TEXT | | 创建时间 |

**答辩一句话**：`parent_id` 为空是一级学科，指向别的 category 就是细分主题。

---

### 框③ `notes`（笔记）★ 字段最多

```
┌──────────────────────────────────┐
│              notes               │
├──────────────────────────────────┤
│ + id: TEXT                 «PK»  │
│   title: TEXT                    │
│   summary: TEXT                  │
│   cover: TEXT                    │
│   content: TEXT                  │
│   author_id: TEXT          «FK»  │
│   subject_id: TEXT         «FK»  │
│   topic_id: TEXT           «FK»  │
│   is_public: INTEGER             │
│   status: TEXT                   │
│   likes: INTEGER                 │
│   favorites: INTEGER             │
│   created_at: TEXT               │
│   updated_at: TEXT               │
└──────────────────────────────────┘
```

| 顺序 | 字段名 | 类型 | 标记 | 说明 |
|------|--------|------|------|------|
| 1 | id | TEXT | **PK** | 主键 |
| 2 | title | TEXT | | 标题 |
| 3 | summary | TEXT | | 摘要 |
| 4 | cover | TEXT | | 封面 |
| 5 | content | TEXT | | Markdown 正文 |
| 6 | author_id | TEXT | **FK→users** | 作者 |
| 7 | subject_id | TEXT | **FK→categories** | 一级学科 |
| 8 | topic_id | TEXT | **FK→categories** | 二级细分 |
| 9 | is_public | INTEGER | | 是否公开 |
| 10 | status | TEXT | | draft / published |
| 11 | likes | INTEGER | | 点赞数 |
| 12 | favorites | INTEGER | | 收藏数 |
| 13 | created_at | TEXT | | 创建时间 |
| 14 | updated_at | TEXT | | 更新时间 |

---

### 框④ `tags`（标签）

```
┌─────────────────────────────┐
│            tags             │
├─────────────────────────────┤
│ + id: TEXT            «PK»  │
│   name: TEXT          «UK»  │
└─────────────────────────────┘
```

| 顺序 | 字段名 | 类型 | 标记 | 说明 |
|------|--------|------|------|------|
| 1 | id | TEXT | **PK** | 主键 |
| 2 | name | TEXT | UK | 标签名，唯一 |

---

### 框⑤ `note_tags`（笔记-标签 中间表）

```
┌─────────────────────────────┐
│         note_tags           │
├─────────────────────────────┤
│ + note_id: TEXT   «PK,FK»   │
│ + tag_id: TEXT    «PK,FK»   │
└─────────────────────────────┘
```

| 顺序 | 字段名 | 类型 | 标记 | 说明 |
|------|--------|------|------|------|
| 1 | note_id | TEXT | **PK + FK→notes** | 联合主键之一 |
| 2 | tag_id | TEXT | **PK + FK→tags** | 联合主键之一 |

**答辩一句话**：这是多对多的中间表，一篇笔记多个标签，一个标签挂多篇笔记。

---

## 2. 关系线怎么连（基数对照）

在 StarUML 用 **Relationship**（或 Association）连线，两端基数按下面填：

| # | 从 | 到 | 基数 | 关系名（线旁文字） | 对应外键 |
|---|----|----|------|--------------------|----------|
| 1 | users | notes | **1** —— **\*** | writes（撰写） | notes.author_id |
| 2 | categories | categories | **1** —— **\*** | parent_of（父子） | categories.parent_id |
| 3 | categories | notes | **1** —— **\*** | subject_of（学科） | notes.subject_id |
| 4 | categories | notes | **1** —— **\*** | topic_of（细分） | notes.topic_id |
| 5 | notes | note_tags | **1** —— **\*** | has | note_tags.note_id |
| 6 | tags | note_tags | **1** —— **\*** | tagged_by | note_tags.tag_id |

### 连线示意（纯文本版）

```
users 1 ──────────── * notes
                         │
categories 1 ── * categories   （自关联：学科→细分）
     │ 1                 │
     ├──── subject_of ── *┤
     └──── topic_of ──── *┘
                         │
notes 1 ── * note_tags * ── 1 tags
```

---

## 3. 推荐操作顺序（10 分钟画完）

1. 先拖 5 个 Entity，改名：`users` / `categories` / `notes` / `tags` / `note_tags`
2. 按上面 **框①→⑤** 逐个加 Column/Attribute（顺序不要乱，和报告表结构一致）
3. 给主键勾 **Primary Key**；外键字段名带 `_id` 的勾 **Foreign Key**（或备注 FK）
4. 再连 6 条关系线，标基数 `1` 和 `*`
5. **File → Export Diagram** 导出 PNG，贴进 Word 报告
6. （可选）**File → Save** 保存 `.mdj` 工程文件一并交

---

## 4. 老师常问 · 标准答法

**Q：为什么 categories 自己连自己？**  
A：实现两级分类。`parent_id` 为空是学科，非空指向所属学科，形成树形结构。

**Q：为什么 notes 有两个指向 categories 的外键？**  
A：一篇笔记必须同时属于一个学科（`subject_id`）和一个细分（`topic_id`）。

**Q：为什么要 note_tags？**  
A：笔记和标签是多对多，关系库必须用中间表，不能只在 notes 里塞一个标签字段。

---

## 5. 导出检查清单

- [ ] 5 个实体都在图上  
- [ ] notes 有 14 个字段  
- [ ] categories 有 parent_id  
- [ ] 有自关联线  
- [ ] 有 subject / topic 两条线指向 notes  
- [ ] note_tags 两边都连上  
- [ ] 已导出 PNG 插入报告  
