import { Router } from 'express'
import { v4 as uuidv4 } from 'uuid'
import db from '../db.js'
import { optionalAuth, requireAuth } from '../middleware/auth.js'
import { fail, ok } from '../utils.js'

const router = Router()

function getTags(noteId) {
  return db
    .prepare(
      `
      SELECT t.name FROM tags t
      INNER JOIN note_tags nt ON nt.tag_id = t.id
      WHERE nt.note_id = ?
      ORDER BY t.name
    `,
    )
    .all(noteId)
    .map((r) => r.name)
}

function mapNote(row) {
  return {
    id: row.id,
    title: row.title,
    summary: row.summary,
    cover: row.cover,
    tags: getTags(row.id),
    author: {
      name: row.author_name,
      avatar: row.author_avatar,
    },
    likes: row.likes,
    favorites: row.favorites,
    subject: row.subject_name,
    topic: row.topic_name,
    isPublic: !!row.is_public,
    content: row.content,
    createdAt: row.created_at,
  }
}

const noteSelect = `
  SELECT
    n.*,
    u.nickname AS author_name,
    u.avatar AS author_avatar,
    s.name AS subject_name,
    t.name AS topic_name
  FROM notes n
  INNER JOIN users u ON u.id = n.author_id
  INNER JOIN categories s ON s.id = n.subject_id
  INNER JOIN categories t ON t.id = n.topic_id
`

router.get('/', optionalAuth, (req, res) => {
  const page = Math.max(1, Number(req.query.page) || 1)
  const pageSize = Math.min(50, Math.max(1, Number(req.query.pageSize) || 12))
  const keyword = String(req.query.keyword || '').trim().toLowerCase()
  const subject = String(req.query.subject || '').trim()
  const topic = String(req.query.topic || '').trim()
  const mine = String(req.query.mine || '') === '1'

  const where = [`n.status = 'published'`]
  const params = []

  if (mine) {
    if (!req.user) return res.status(401).json(fail('未登录', 401))
    where.push('n.author_id = ?')
    params.push(req.user.id)
  } else {
    where.push('n.is_public = 1')
  }

  if (subject) {
    where.push('s.name = ?')
    params.push(subject)
  }
  if (topic) {
    where.push('t.name = ?')
    params.push(topic)
  }
  if (keyword) {
    where.push(
      `(LOWER(n.title) LIKE ? OR LOWER(n.summary) LIKE ? OR LOWER(s.name) LIKE ? OR LOWER(t.name) LIKE ?)`,
    )
    const like = `%${keyword}%`
    params.push(like, like, like, like)
  }

  const whereSql = where.length ? `WHERE ${where.join(' AND ')}` : ''
  const total = db
    .prepare(
      `
      SELECT COUNT(*) AS c
      FROM notes n
      INNER JOIN categories s ON s.id = n.subject_id
      INNER JOIN categories t ON t.id = n.topic_id
      ${whereSql}
    `,
    )
    .get(...params).c

  const rows = db
    .prepare(
      `
      ${noteSelect}
      ${whereSql}
      ORDER BY n.created_at DESC
      LIMIT ? OFFSET ?
    `,
    )
    .all(...params, pageSize, (page - 1) * pageSize)

  res.json(
    ok({
      list: rows.map(mapNote),
      total,
      page,
      pageSize,
    }),
  )
})

router.get('/:id', (req, res) => {
  const row = db.prepare(`${noteSelect} WHERE n.id = ?`).get(req.params.id)
  if (!row) return res.status(404).json(fail('笔记不存在'))
  res.json(ok(mapNote(row)))
})

router.post('/', requireAuth, (req, res) => {
  const title = String(req.body?.title || '').trim()
  const subjectName = String(req.body?.subject || '').trim()
  const topicName = String(req.body?.topic || '').trim()
  const content = String(req.body?.content || '')
  const tags = Array.isArray(req.body?.tags) ? req.body.tags.map(String) : []
  const isPublic = req.body?.isPublic !== false
  const status = req.body?.status === 'draft' ? 'draft' : 'published'
  const id = req.body?.id ? String(req.body.id) : ''

  if (!title) return res.status(400).json(fail('标题不能为空'))
  if (!subjectName) return res.status(400).json(fail('请选择学科'))
  if (!topicName) return res.status(400).json(fail('请选择细分主题'))

  const subject = db
    .prepare('SELECT * FROM categories WHERE name = ? AND parent_id IS NULL')
    .get(subjectName)
  if (!subject) return res.status(400).json(fail('学科不存在'))

  const topic = db
    .prepare('SELECT * FROM categories WHERE name = ? AND parent_id = ?')
    .get(topicName, subject.id)
  if (!topic) return res.status(400).json(fail('细分主题不存在'))

  const summary =
    content
      .replace(/[#>*`_\-\[\]()]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 80) || title
  const cover = `https://placehold.co/600x360/409EFF/ffffff?text=${encodeURIComponent(title.slice(0, 8))}`
  const now = new Date().toISOString()

  const syncTags = db.transaction((noteId, tagNames) => {
    db.prepare('DELETE FROM note_tags WHERE note_id = ?').run(noteId)
    const findTag = db.prepare('SELECT id FROM tags WHERE name = ?')
    const insertTag = db.prepare('INSERT INTO tags (id, name) VALUES (?, ?)')
    const link = db.prepare('INSERT INTO note_tags (note_id, tag_id) VALUES (?, ?)')
    for (const name of tagNames) {
      const trimmed = name.trim()
      if (!trimmed) continue
      let tag = findTag.get(trimmed)
      if (!tag) {
        const tagId = `tag-${uuidv4().slice(0, 8)}`
        insertTag.run(tagId, trimmed)
        tag = { id: tagId }
      }
      link.run(noteId, tag.id)
    }
  })

  if (id) {
    const existed = db.prepare('SELECT * FROM notes WHERE id = ?').get(id)
    if (!existed) return res.status(404).json(fail('笔记不存在'))
    if (existed.author_id !== req.user.id && req.user.role !== 'admin') {
      return res.status(403).json(fail('无权编辑该笔记', 403))
    }

    db.prepare(
      `
      UPDATE notes SET
        title = ?, summary = ?, cover = ?, content = ?,
        subject_id = ?, topic_id = ?, is_public = ?, status = ?, updated_at = ?
      WHERE id = ?
    `,
    ).run(
      title,
      summary,
      cover,
      content,
      subject.id,
      topic.id,
      isPublic ? 1 : 0,
      status,
      now,
      id,
    )
    syncTags(id, tags)
    return res.json(ok({ id, status }))
  }

  const noteId = `note-${uuidv4().slice(0, 8)}`
  db.prepare(
    `
    INSERT INTO notes (
      id, title, summary, cover, content, author_id, subject_id, topic_id,
      is_public, status, likes, favorites, created_at, updated_at
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?)
  `,
  ).run(
    noteId,
    title,
    summary,
    cover,
    content,
    req.user.id,
    subject.id,
    topic.id,
    isPublic ? 1 : 0,
    status,
    now,
    now,
  )
  syncTags(noteId, tags)
  return res.json(ok({ id: noteId, status }))
})

router.get('/:id/ai-summary', (req, res) => {
  const row = db.prepare('SELECT title, summary, subject_id, topic_id FROM notes WHERE id = ?').get(
    req.params.id,
  )
  if (!row) return res.status(404).json(fail('笔记不存在'))
  const subject = db.prepare('SELECT name FROM categories WHERE id = ?').get(row.subject_id)?.name
  const topic = db.prepare('SELECT name FROM categories WHERE id = ?').get(row.topic_id)?.name
  const text = `这篇笔记《${row.title}》属于「${subject} / ${topic}」。${row.summary} 建议先抓住核心定义，再结合例题或案例巩固，最后整理可迁移的方法要点。`
  res.json(ok({ summary: text }))
})

export default router
