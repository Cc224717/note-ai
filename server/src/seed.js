import crypto from 'node:crypto'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { v4 as uuidv4 } from 'uuid'
import db, { initSchema } from './db.js'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const force = process.argv.includes('--force') || process.env.FORCE_SEED === '1'

function hashPassword(password) {
  return crypto.createHash('sha256').update(String(password)).digest('hex')
}

function nowIso(offsetDays = 0) {
  return new Date(Date.now() - offsetDays * 86400000).toISOString()
}

initSchema()

if (force) {
  console.log('[seed] FORCE mode: clearing tables...')
  db.exec(`
    DELETE FROM note_tags;
    DELETE FROM notes;
    DELETE FROM tags;
    DELETE FROM categories;
    DELETE FROM users;
  `)
}

const userCount = db.prepare('SELECT COUNT(*) AS c FROM users').get().c
if (userCount > 0) {
  console.log('[seed] Database already has data, skip. (use --force to rebuild)')
  process.exit(0)
}

const seedNotes = JSON.parse(
  fs.readFileSync(path.join(__dirname, 'seed-notes.json'), 'utf8'),
).notes

const insertUser = db.prepare(`
  INSERT INTO users (id, username, password_hash, nickname, avatar, role, status, created_at)
  VALUES (@id, @username, @password_hash, @nickname, @avatar, @role, @status, @created_at)
`)

const insertCategory = db.prepare(`
  INSERT INTO categories (id, name, description, color, parent_id, created_at)
  VALUES (@id, @name, @description, @color, @parent_id, @created_at)
`)

const insertNote = db.prepare(`
  INSERT INTO notes (
    id, title, summary, cover, content, author_id, subject_id, topic_id,
    is_public, status, likes, favorites, created_at, updated_at
  ) VALUES (
    @id, @title, @summary, @cover, @content, @author_id, @subject_id, @topic_id,
    @is_public, @status, @likes, @favorites, @created_at, @updated_at
  )
`)

const insertTag = db.prepare(`INSERT INTO tags (id, name) VALUES (@id, @name)`)
const insertNoteTag = db.prepare(
  `INSERT INTO note_tags (note_id, tag_id) VALUES (@note_id, @tag_id)`,
)

const authors = [
  { id: 'u-admin', username: 'admin', nickname: '管理员', role: 'admin' },
  { id: 'u-alice', username: 'alice', nickname: 'Alice', role: 'student' },
  { id: 'u-bob', username: 'bob', nickname: 'Bob', role: 'student' },
  { id: 'u-cindy', username: 'cindy', nickname: 'Cindy', role: 'student' },
  { id: 'u-david', username: 'david', nickname: 'David', role: 'student' },
  { id: 'u-eva', username: 'eva', nickname: 'Eva', role: 'student' },
]

const categoryDefs = [
  {
    id: 'sub-cs',
    name: '计算机',
    description: '编程、系统、网络与数据相关',
    color: '#1677ff',
    children: [
      ['top-cs-ds', '数据结构', '线性表、树、图等', '#1677ff'],
      ['top-cs-os', '操作系统', '进程、内存与调度', '#3b82f6'],
      ['top-cs-net', '计算机网络', 'TCP/IP 与协议', '#60a5fa'],
      ['top-cs-db', '数据库', '关系模型与 SQL', '#93c5fd'],
    ],
  },
  {
    id: 'sub-math',
    name: '数学',
    description: '高数、线代与概率统计',
    color: '#6d28d9',
    children: [
      ['top-math-calc', '高等数学', '极限、导数与积分', '#6d28d9'],
      ['top-math-la', '线性代数', '矩阵与线性变换', '#7c3aed'],
      ['top-math-prob', '概率统计', '概率与推断', '#8b5cf6'],
    ],
  },
  {
    id: 'sub-phy',
    name: '物理',
    description: '力学与电磁学等',
    color: '#0ea5e9',
    children: [
      ['top-phy-mech', '力学', '牛顿定律与受力分析', '#0ea5e9'],
      ['top-phy-em', '电磁学', '电场、磁场与高斯', '#38bdf8'],
    ],
  },
  {
    id: 'sub-en',
    name: '英语',
    description: '词汇、听力与写作',
    color: '#10b981',
    children: [
      ['top-en-vocab', '词汇', '词根词缀与语境', '#10b981'],
      ['top-en-write', '写作', '摘要与学术写作', '#34d399'],
      ['top-en-listen', '听力', '精听与笔记方法', '#6ee7b7'],
    ],
  },
  {
    id: 'sub-biz',
    name: '经济管理',
    description: '经济与管理基础',
    color: '#f59e0b',
    children: [
      ['top-biz-micro', '微观经济', '供需与弹性', '#f59e0b'],
      ['top-biz-mgmt', '管理学', '组织与激励', '#fbbf24'],
    ],
  },
  {
    id: 'sub-se',
    name: '软件工程',
    description: '需求、测试与过程管理',
    color: '#ef4444',
    children: [
      ['top-se-req', '需求分析', '用户故事与验收', '#ef4444'],
      ['top-se-test', '软件测试', '黑盒白盒与用例', '#f87171'],
      ['top-se-agile', '敏捷开发', 'Scrum 与迭代', '#fca5a5'],
    ],
  },
  {
    id: 'sub-hum',
    name: '人文社科',
    description: '历史、哲学与思政',
    color: '#ec4899',
    children: [
      ['top-hum-hist', '近现代史', '近现代史纲要', '#ec4899'],
      ['top-hum-marx', '马克思主义原理', '唯物论与辩证法', '#f472b6'],
    ],
  },
  {
    id: 'sub-art',
    name: '艺术设计',
    description: '视觉设计与设计学',
    color: '#8b5cf6',
    children: [
      ['top-art-ui', 'UI设计', '层级、留白与对齐', '#8b5cf6'],
      ['top-art-color', '色彩', '色相环与配色', '#a78bfa'],
      ['top-art-dt', '设计思维', '五步法与原型', '#c4b5fd'],
    ],
  },
  {
    id: 'sub-note',
    name: '随笔',
    description: '学习方法与实践记录',
    color: '#64748b',
    children: [
      ['top-note-method', '学习方法', '节奏与复盘', '#64748b'],
      ['top-note-practice', '实践周报', '项目进展与计划', '#94a3b8'],
    ],
  },
]

const seed = db.transaction(() => {
  for (const u of authors) {
    insertUser.run({
      id: u.id,
      username: u.username,
      password_hash: hashPassword('123456'),
      nickname: u.nickname,
      avatar: `https://api.dicebear.com/7.x/avataaars/svg?seed=${encodeURIComponent(u.username)}`,
      role: u.role,
      status: 'normal',
      created_at: nowIso(30),
    })
  }

  const subjectByName = new Map()
  const topicByKey = new Map()

  for (const sub of categoryDefs) {
    insertCategory.run({
      id: sub.id,
      name: sub.name,
      description: sub.description,
      color: sub.color,
      parent_id: null,
      created_at: nowIso(20),
    })
    subjectByName.set(sub.name, sub.id)
    for (const [id, name, description, color] of sub.children) {
      insertCategory.run({
        id,
        name,
        description,
        color,
        parent_id: sub.id,
        created_at: nowIso(20),
      })
      topicByKey.set(`${sub.name}::${name}`, id)
    }
  }

  const tagIdByName = new Map()
  function ensureTag(name) {
    if (tagIdByName.has(name)) return tagIdByName.get(name)
    const id = `tag-${uuidv4().slice(0, 8)}`
    insertTag.run({ id, name })
    tagIdByName.set(name, id)
    return id
  }

  seedNotes.forEach((def, i) => {
    const subjectId = subjectByName.get(def.subject)
    const topicId = topicByKey.get(`${def.subject}::${def.topic}`)
    if (!subjectId || !topicId) {
      throw new Error(`分类缺失: ${def.subject} / ${def.topic}`)
    }
    const author = authors[1 + (i % 5)]
    const noteId = `note-${i + 1}`
    const createdAt = nowIso(i)

    insertNote.run({
      id: noteId,
      title: `${def.title}（#${i + 1}）`,
      summary: def.summary,
      cover: def.cover,
      content: def.content,
      author_id: author.id,
      subject_id: subjectId,
      topic_id: topicId,
      is_public: 1,
      status: 'published',
      likes: 20 + ((i * 17) % 200),
      favorites: 5 + ((i * 11) % 80),
      created_at: createdAt,
      updated_at: createdAt,
    })

    for (const tagName of def.tags) {
      insertNoteTag.run({ note_id: noteId, tag_id: ensureTag(tagName) })
    }
  })
})

seed()
console.log(`[seed] OK · ${seedNotes.length} notes with full content`)
console.log('[seed] demo accounts: admin/123456, alice/123456')
