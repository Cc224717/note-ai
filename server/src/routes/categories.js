import { Router } from 'express'
import { v4 as uuidv4 } from 'uuid'
import db from '../db.js'
import { requireAuth } from '../middleware/auth.js'
import { fail, ok } from '../utils.js'

const router = Router()

const DEFAULT_COLORS = [
  '#1677ff',
  '#6d28d9',
  '#0ea5e9',
  '#10b981',
  '#f59e0b',
  '#ef4444',
  '#ec4899',
  '#8b5cf6',
  '#64748b',
]

function noteCountExpr() {
  return `
    (
      SELECT COUNT(*) FROM notes n
      WHERE n.status = 'published'
        AND (n.subject_id = c.id OR n.topic_id = c.id)
    )
  `
}

function listCategories() {
  return db
    .prepare(
      `
      SELECT
        c.id,
        c.name,
        c.description,
        c.color,
        c.parent_id AS parentId,
        c.created_at AS createdAt,
        ${noteCountExpr()} AS noteCount
      FROM categories c
      ORDER BY CASE WHEN c.parent_id IS NULL THEN 0 ELSE 1 END, c.created_at ASC, c.name ASC
    `,
    )
    .all()
    .map((row) => ({
      ...row,
      parentId: row.parentId ?? null,
      noteCount: Number(row.noteCount || 0),
    }))
}

function buildTree(list) {
  const subjects = list.filter((c) => !c.parentId)
  return subjects.map((s) => ({
    ...s,
    children: list.filter((c) => c.parentId === s.id),
  }))
}

router.get('/', (_req, res) => {
  res.json(ok(listCategories()))
})

router.get('/tree', (_req, res) => {
  res.json(ok(buildTree(listCategories())))
})

router.post('/', requireAuth, (req, res) => {
  const name = String(req.body?.name || '').trim()
  const description = String(req.body?.description || '').trim()
  const color = String(req.body?.color || '').trim()
  const parentId =
    req.body?.parentId === undefined || req.body?.parentId === null || req.body?.parentId === ''
      ? null
      : String(req.body.parentId)
  const id = req.body?.id ? String(req.body.id) : ''

  if (!name) return res.status(400).json(fail('名称不能为空'))

  if (parentId) {
    const parent = db
      .prepare('SELECT id FROM categories WHERE id = ? AND parent_id IS NULL')
      .get(parentId)
    if (!parent) return res.status(400).json(fail('所属学科不存在'))
  }

  const duplicated = db
    .prepare(
      `
      SELECT id FROM categories
      WHERE name = ? AND IFNULL(parent_id, '') = IFNULL(?, '') AND id != ?
    `,
    )
    .get(name, parentId, id || '__new__')
  if (duplicated) {
    return res
      .status(400)
      .json(fail(parentId ? '该学科下已有同名细分' : '学科名称已存在'))
  }

  if (id) {
    const current = db.prepare('SELECT * FROM categories WHERE id = ?').get(id)
    if (!current) return res.status(404).json(fail('分类不存在'))

    db.prepare(
      `
      UPDATE categories
      SET name = ?, description = ?, color = ?
      WHERE id = ?
    `,
    ).run(name, description || current.description, color || current.color, id)

    const updated = listCategories().find((c) => c.id === id)
    return res.json(ok(updated))
  }

  let nextColor = color
  if (!nextColor) {
    if (parentId) {
      nextColor =
        db.prepare('SELECT color FROM categories WHERE id = ?').get(parentId)?.color ||
        DEFAULT_COLORS[0]
    } else {
      const subjectCount = db
        .prepare('SELECT COUNT(*) AS c FROM categories WHERE parent_id IS NULL')
        .get().c
      nextColor = DEFAULT_COLORS[subjectCount % DEFAULT_COLORS.length]
    }
  }

  const newId = `${parentId ? 'top' : 'sub'}-${uuidv4().slice(0, 8)}`
  const createdAt = new Date().toISOString()
  db.prepare(
    `
    INSERT INTO categories (id, name, description, color, parent_id, created_at)
    VALUES (?, ?, ?, ?, ?, ?)
  `,
  ).run(newId, name, description, nextColor, parentId, createdAt)

  const created = listCategories().find((c) => c.id === newId)
  return res.json(ok(created))
})

router.post('/ensure-topic', requireAuth, (req, res) => {
  const subjectId = String(req.body?.subjectId || '')
  const topicName = String(req.body?.topicName || '').trim()
  if (!topicName) return res.status(400).json(fail('细分名称不能为空'))

  const subject = db
    .prepare('SELECT * FROM categories WHERE id = ? AND parent_id IS NULL')
    .get(subjectId)
  if (!subject) return res.status(400).json(fail('请先选择学科'))

  const existed = db
    .prepare('SELECT id FROM categories WHERE name = ? AND parent_id = ?')
    .get(topicName, subjectId)
  if (existed) {
    const item = listCategories().find((c) => c.id === existed.id)
    return res.json(ok(item))
  }

  const newId = `top-${uuidv4().slice(0, 8)}`
  const createdAt = new Date().toISOString()
  db.prepare(
    `
    INSERT INTO categories (id, name, description, color, parent_id, created_at)
    VALUES (?, ?, '', ?, ?, ?)
  `,
  ).run(newId, topicName, subject.color, subjectId, createdAt)

  return res.json(ok(listCategories().find((c) => c.id === newId)))
})

router.delete('/:id', requireAuth, (req, res) => {
  const id = req.params.id
  const target = db.prepare('SELECT * FROM categories WHERE id = ?').get(id)
  if (!target) return res.status(404).json(fail('分类不存在'))

  if (!target.parent_id) {
    const children = db
      .prepare('SELECT COUNT(*) AS c FROM categories WHERE parent_id = ?')
      .get(id).c
    if (children > 0) {
      return res.status(400).json(fail('请先删除该学科下的全部分细主题'))
    }
  }

  const noteCount = db
    .prepare(
      `
      SELECT COUNT(*) AS c FROM notes
      WHERE subject_id = ? OR topic_id = ?
    `,
    )
    .get(id, id).c
  if (noteCount > 0) {
    return res
      .status(400)
      .json(fail(target.parent_id ? '该细分下仍有笔记，无法删除' : '该学科下仍有笔记，无法删除'))
  }

  db.prepare('DELETE FROM categories WHERE id = ?').run(id)
  return res.json(ok(true))
})

export default router
