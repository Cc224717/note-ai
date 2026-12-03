import type { NoteCategory, CategoryTreeNode } from '@/api/category'
import type { NoteItem } from '@/api/note'
import type { GraphData, GraphNoteOption } from '@/api/graph'
import type { AdminDashboardData, AdminReviewRow, AdminUserRow } from '@/api/admin'
import type { UserInfo } from '@/api/auth'
import type { OperationLogRow, LogOptions, LogStats, LogFileInfo } from '@/api/log'
import { buildCategoryTree } from '@/api/category'

const now = '2026-03-01T10:00:00.000Z'

export const DEMO_USERS: Record<string, { password: string; userInfo: UserInfo }> = {
  alice: {
    password: '123456',
    userInfo: {
      id: 'u-alice',
      username: 'alice',
      nickname: 'Alice',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=alice',
      role: 'student',
    },
  },
  admin: {
    password: '123456',
    userInfo: {
      id: 'u-admin',
      username: 'admin',
      nickname: '管理员',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=admin',
      role: 'admin',
    },
  },
}

export const demoCategories: NoteCategory[] = [
  {
    id: 'sub-cs',
    name: '计算机',
    description: '编程、系统、网络与数据相关',
    color: '#1677ff',
    noteCount: 4,
    parentId: null,
    createdAt: now,
  },
  {
    id: 'top-cs-ds',
    name: '数据结构',
    description: '线性表、树、图等',
    color: '#1677ff',
    noteCount: 2,
    parentId: 'sub-cs',
    createdAt: now,
  },
  {
    id: 'top-cs-os',
    name: '操作系统',
    description: '进程、内存与调度',
    color: '#3b82f6',
    noteCount: 1,
    parentId: 'sub-cs',
    createdAt: now,
  },
  {
    id: 'sub-math',
    name: '数学',
    description: '高数、线代与概率统计',
    color: '#6d28d9',
    noteCount: 1,
    parentId: null,
    createdAt: now,
  },
  {
    id: 'top-math-calc',
    name: '高等数学',
    description: '极限、导数与积分',
    color: '#6d28d9',
    noteCount: 1,
    parentId: 'sub-math',
    createdAt: now,
  },
  {
    id: 'sub-se',
    name: '软件工程',
    description: '需求、设计与测试',
    color: '#0f766e',
    noteCount: 1,
    parentId: null,
    createdAt: now,
  },
  {
    id: 'top-se-req',
    name: '需求分析',
    description: '用例与需求文档',
    color: '#0f766e',
    noteCount: 1,
    parentId: 'sub-se',
    createdAt: now,
  },
]

export function getDemoCategoryTree(): CategoryTreeNode[] {
  return buildCategoryTree(demoCategories)
}

/** 可变演示笔记（点赞/收藏会改这份内存数据） */
export const demoNotes: NoteItem[] = [
  {
    id: 'note-1',
    title: '数据结构入门：线性表与链表',
    summary: '梳理线性表与链表的基本操作、时间复杂度与常见坑。',
    cover: 'https://placehold.co/600x360/409EFF/ffffff?text=Linked+List',
    tags: ['链表', '指针'],
    author: {
      name: 'Alice',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=alice',
    },
    likes: 36,
    favorites: 12,
    views: 128,
    liked: false,
    favorited: false,
    subject: '计算机',
    topic: '数据结构',
    isPublic: true,
    status: 'published',
    content: `# 数据结构入门：线性表与链表

## 线性表
线性表是 n 个数据元素的有限序列，常见实现：
- **顺序表**：数组连续存储，随机访问 O(1)，插入删除可能 O(n)
- **链表**：结点 + 指针，插入删除 O(1)（已知位置），访问 O(n)

## 单链表核心操作
1. 头插 / 尾插
2. 按值查找、按位查找
3. 删除结点时注意保存后继

## 易错点
- 空链表与单结点边界
- 断链：先接后继再改指针
- 野指针：释放后置空

> 在线演示数据，本地启动后端可读写真实数据库。
`,
    createdAt: '2026-01-10T00:00:00.000Z',
  },
  {
    id: 'note-2',
    title: '待审核：红黑树核心思想',
    summary: '红黑树平衡性质与旋转，提交审核示例。',
    cover: 'https://placehold.co/600x360/E6A23C/ffffff?text=RBT',
    tags: ['红黑树', '平衡树'],
    author: {
      name: 'Alice',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=alice',
    },
    likes: 0,
    favorites: 0,
    views: 3,
    liked: false,
    favorited: false,
    subject: '计算机',
    topic: '数据结构',
    isPublic: true,
    status: 'pending',
    content: `# 红黑树核心思想

红黑树通过颜色约束保持近似平衡：
1. 结点非红即黑
2. 根为黑
3. 红结点孩子必黑
4. 任意路径黑高相同

旋转 + 变色用于插入/删除后修复。

> 本条为「待审核」状态，方便演示管理端审核流。
`,
    createdAt: '2026-01-11T00:00:00.000Z',
  },
  {
    id: 'note-3',
    title: '进程与线程：调度与上下文切换',
    summary: '理解 PCB、时间片、用户态/内核态切换成本。',
    cover: 'https://placehold.co/600x360/3b82f6/ffffff?text=OS',
    tags: ['进程', '调度'],
    author: {
      name: 'Alice',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=alice',
    },
    likes: 22,
    favorites: 8,
    views: 96,
    liked: false,
    favorited: false,
    subject: '计算机',
    topic: '操作系统',
    isPublic: true,
    status: 'published',
    content: `# 进程与线程

## 进程
资源分配的基本单位，拥有独立地址空间。

## 线程
CPU 调度的基本单位，同进程内共享内存。

## 上下文切换
保存/恢复寄存器与页表等，频繁切换会带来开销。
`,
    createdAt: '2026-02-02T08:00:00.000Z',
  },
  {
    id: 'note-4',
    title: '极限与连续：直觉到定义',
    summary: 'ε-δ 语言入门，以及常见极限求法。',
    cover: 'https://placehold.co/600x360/6d28d9/ffffff?text=Calc',
    tags: ['极限', '连续'],
    author: {
      name: '小林',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=bob',
    },
    likes: 18,
    favorites: 6,
    views: 74,
    liked: false,
    favorited: false,
    subject: '数学',
    topic: '高等数学',
    isPublic: true,
    status: 'published',
    content: `# 极限与连续

## 直观理解
x 靠近 a 时，f(x) 靠近 L。

## ε-δ 定义（简述）
∀ε>0，∃δ>0，当 0<|x-a|<δ 时，|f(x)-L|<ε。

## 常用技巧
等价无穷小、洛必达、夹逼定理。
`,
    createdAt: '2026-02-12T09:30:00.000Z',
  },
  {
    id: 'note-5',
    title: '用例图怎么画才清晰',
    summary: '参与者、用例、包含/扩展关系的取舍。',
    cover: 'https://placehold.co/600x360/0f766e/ffffff?text=UML',
    tags: ['UML', '用例'],
    author: {
      name: '小林',
      avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=bob',
    },
    likes: 15,
    favorites: 5,
    views: 61,
    liked: false,
    favorited: false,
    subject: '软件工程',
    topic: '需求分析',
    isPublic: true,
    status: 'published',
    content: `# 用例图怎么画才清晰

1. 先找参与者（谁用系统）
2. 用例用动宾短语命名（登录系统、发布笔记）
3. include 抽公共步骤，extend 表示可选扩展
4. 一张图不要塞太多用例
`,
    createdAt: '2026-02-20T11:00:00.000Z',
  },
]

export function getDemoGraphOptions(): GraphNoteOption[] {
  return demoNotes
    .filter((n) => n.status === 'published')
    .map((n) => ({
      id: n.id,
      title: n.title,
      summary: n.summary,
      subject: n.subject,
      topic: n.topic,
      subjectId: demoCategories.find((c) => c.name === n.subject && !c.parentId)?.id || '',
      topicId:
        demoCategories.find((c) => c.name === n.topic && c.parentId)?.id || '',
      updatedAt: n.createdAt,
      tags: n.tags,
    }))
}

export function getDemoGraphData(noteId?: string): GraphData {
  const note = demoNotes.find((n) => n.id === noteId) || demoNotes[0]
  const rootId = `g-${note.id}`
  return {
    meta: {
      title: `${note.topic}知识图谱`,
      description: `围绕「${note.title}」自动生成的演示图谱`,
      subject: note.subject,
      topic: note.topic,
      noteId: note.id,
      noteTitle: note.title,
      tags: note.tags,
      source: 'demo',
    },
    nodes: [
      { id: rootId, name: note.topic, label: 'Graph', level: 0, noteId: note.id },
      { id: `${rootId}-s1`, name: '核心概念', label: 'Section', level: 1, noteId: note.id },
      { id: `${rootId}-s2`, name: '常见题型', label: 'Section', level: 1, noteId: note.id },
      {
        id: `${rootId}-c1`,
        name: note.tags[0] || '要点 A',
        label: 'Concept',
        level: 2,
        desc: note.summary,
        noteId: note.id,
      },
      {
        id: `${rootId}-c2`,
        name: note.tags[1] || '要点 B',
        label: 'Concept',
        level: 2,
        desc: '演示关联概念',
        noteId: note.id,
      },
      {
        id: `${rootId}-c3`,
        name: '易错点',
        label: 'Concept',
        level: 2,
        desc: '边界条件与常见误区',
        noteId: note.id,
      },
    ],
    links: [
      { id: 'l1', source: rootId, target: `${rootId}-s1`, relation: '包含' },
      { id: 'l2', source: rootId, target: `${rootId}-s2`, relation: '包含' },
      { id: 'l3', source: `${rootId}-s1`, target: `${rootId}-c1`, relation: '细化为' },
      { id: 'l4', source: `${rootId}-s1`, target: `${rootId}-c2`, relation: '细化为' },
      { id: 'l5', source: `${rootId}-s2`, target: `${rootId}-c3`, relation: '关联' },
    ],
  }
}

/** 可变用户列表（演示站可改状态） */
export const demoAdminUsers: AdminUserRow[] = [
  {
    id: 'u-admin',
    username: 'admin',
    nickname: '管理员',
    avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=admin',
    role: 'admin',
    status: 'normal',
    createdAt: '2025-01-01T00:00:00.000Z',
    noteCount: 0,
  },
  {
    id: 'u-alice',
    username: 'alice',
    nickname: 'Alice',
    avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=alice',
    role: 'student',
    status: 'normal',
    createdAt: '2025-01-01T00:00:00.000Z',
    noteCount: 3,
  },
  {
    id: 'u-bob',
    username: 'bob',
    nickname: '小林',
    avatar: 'https://api.dicebear.com/7.x/avataaars/svg?seed=bob',
    role: 'student',
    status: 'normal',
    createdAt: '2025-06-01T00:00:00.000Z',
    noteCount: 2,
  },
]

export function getDemoAdminUsers(): AdminUserRow[] {
  return demoAdminUsers
}

export function getDemoReviewRows(): AdminReviewRow[] {
  return demoNotes.map((n) => ({
    id: n.id,
    title: n.title,
    summary: n.summary,
    author: n.author.name,
    subject: n.subject,
    topic: n.topic,
    submitAt: n.createdAt,
    status:
      n.status === 'pending'
        ? '待审核'
        : n.status === 'rejected'
          ? '已驳回'
          : n.status === 'offline'
            ? '已下架'
            : '已发布',
    rawStatus: n.status || 'published',
    rejectReason: n.rejectReason,
  }))
}

export function getDemoDashboard(): AdminDashboardData {
  const published = demoNotes.filter((n) => n.status === 'published').length
  const pending = demoNotes.filter((n) => n.status === 'pending').length
  return {
    userCount: 3,
    studentCount: 2,
    noteCount: demoNotes.length,
    pendingCount: pending,
    publishedCount: published,
    rejectedCount: 0,
    offlineCount: 0,
    trend: {
      days: ['02-26', '02-27', '02-28', '03-01', '03-02', '03-03', '03-04'],
      newUsers: [0, 1, 0, 0, 1, 0, 0],
      newNotes: [1, 0, 1, 1, 0, 1, 1],
    },
    categoryStats: [
      { name: '计算机', value: 3 },
      { name: '数学', value: 1 },
      { name: '软件工程', value: 1 },
    ],
    hotNotes: demoNotes
      .filter((n) => n.status === 'published')
      .map((n) => ({ ...n, hotScore: n.likes * 2 + n.favorites + (n.views || 0) }))
      .sort((a, b) => (b.hotScore || 0) - (a.hotScore || 0))
      .slice(0, 5),
  }
}

export function getDemoLogs(): OperationLogRow[] {
  return [
    {
      id: 1,
      traceId: 'demotrace0000001',
      userId: 'u-alice',
      username: 'alice',
      role: 'student',
      module: 'auth',
      action: '登录',
      opType: 'LOGIN',
      httpMethod: 'POST',
      uri: '/api/auth/login',
      queryString: null,
      targetId: null,
      handler: 'AuthController.login',
      resultSummary: '登录成功',
      success: true,
      resultCode: 0,
      errorMessage: null,
      ip: '127.0.0.1',
      userAgent: 'DemoBrowser',
      costMs: 12,
      createdAt: '2026-03-04T08:00:00.000Z',
    },
    {
      id: 2,
      traceId: 'demotrace0000002',
      userId: 'u-alice',
      username: 'alice',
      role: 'student',
      module: 'note',
      action: '查看笔记',
      opType: 'READ',
      httpMethod: 'GET',
      uri: '/api/notes/note-1',
      queryString: null,
      targetId: 'note-1',
      handler: 'NoteController.detail',
      resultSummary: 'ok',
      success: true,
      resultCode: 0,
      errorMessage: null,
      ip: '127.0.0.1',
      userAgent: 'DemoBrowser',
      costMs: 8,
      createdAt: '2026-03-04T08:01:00.000Z',
    },
    {
      id: 3,
      traceId: 'demotrace0000003',
      userId: 'u-admin',
      username: 'admin',
      role: 'admin',
      module: 'admin',
      action: '打开看板',
      opType: 'READ',
      httpMethod: 'GET',
      uri: '/api/admin/dashboard',
      queryString: null,
      targetId: null,
      handler: 'AdminController.dashboard',
      resultSummary: 'ok',
      success: true,
      resultCode: 0,
      errorMessage: null,
      ip: '127.0.0.1',
      userAgent: 'DemoBrowser',
      costMs: 15,
      createdAt: '2026-03-04T09:00:00.000Z',
    },
  ]
}

export function getDemoLogOptions(): LogOptions {
  return {
    modules: ['auth', 'note', 'admin', 'agent'],
    types: [
      { value: 'LOGIN', label: '登录' },
      { value: 'READ', label: '读取' },
      { value: 'WRITE', label: '写入' },
    ],
  }
}

export function getDemoLogStats(): LogStats {
  return {
    total: 3,
    todayCount: 3,
    todayFailed: 0,
    rangeCount: 3,
    rangeFailed: 0,
    activeUsers: 2,
    avgCostMs: 12,
    byModule: [
      { name: 'auth', value: 1 },
      { name: 'note', value: 1 },
      { name: 'admin', value: 1 },
    ],
    byType: [
      { name: 'LOGIN', value: 1 },
      { name: 'READ', value: 2 },
    ],
    topUsers: [
      { name: 'alice', value: 2 },
      { name: 'admin', value: 1 },
    ],
    slowest: [
      {
        id: 3,
        opType: 'READ',
        module: 'admin',
        action: '打开看板',
        username: 'admin',
        costMs: 15,
        createdAt: '2026-03-04T09:00:00.000Z',
      },
    ],
    trend: [
      { date: '03-02', total: 1, failed: 0 },
      { date: '03-03', total: 1, failed: 0 },
      { date: '03-04', total: 3, failed: 0 },
    ],
    queueSize: 0,
    dropped: 0,
    days: 7,
  }
}

export function getDemoLogFiles(): LogFileInfo[] {
  return [
    {
      name: 'noteai-demo.log',
      description: '在线演示日志（占位）',
      size: 2048,
      modifiedAt: now,
    },
  ]
}
