import { Router } from 'express'
import db from '../db.js'
import { requireAuth } from '../middleware/auth.js'
import { fail, hashPassword, ok } from '../utils.js'

const router = Router()

function requireAdmin(req, res, next) {
  if (!req.user || req.user.role !== 'admin') {
    return res.status(403).json(fail('需要管理员权限', 403))
  }
  next()
}

router.use(requireAuth, requireAdmin)

function mapNoteStatus(status) {
  if (status === 'pending') return '待审核'
  if (status === 'published') return '已通过'
  if (status === 'rejected') return '已驳回'
  if (status === 'draft') return '草稿'
  return status
}

/** GET /api/admin/users */
router.get('/users', (_req, res) => {
  const rows = db
    .prepare(
      `
      SELECT
        u.id,
        u.username,
        u.nickname,
        u.avatar,
        u.role,
        COALESCE(u.status, 'normal') AS status,
        u.created_at AS createdAt,
        (
          SELECT COUNT(*) FROM notes n WHERE n.author_id = u.id
        ) AS noteCount
      FROM users u
      ORDER BY u.created_at DESC
    `,
    )
    .all()

  return res.json(
    ok(
      rows.map((r) => ({
        id: r.id,
        username: r.username,
        nickname: r.nickname,
        avatar: r.avatar,
        role: r.role,
        status: r.status || 'normal',
        createdAt: r.createdAt,
        noteCount: Number(r.noteCount) || 0,
      })),
    ),
  )
})

/** PUT /api/admin/users/:id/status */
router.put('/users/:id/status', (req, res) => {
  const id = req.params.id
  const status = String(req.body?.status || '')
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(id)
  if (!user) return res.status(404).json(fail('用户不存在'))
  if (user.role === 'admin') return res.status(400).json(fail('不能禁用管理员账号'))
  if (status !== 'normal' && status !== 'disabled') {
    return res.status(400).json(fail('状态非法'))
  }
  db.prepare('UPDATE users SET status = ? WHERE id = ?').run(status, id)
  return res.json(ok(true))
})

/** POST /api/admin/users/:id/reset-password */
router.post('/users/:id/reset-password', (req, res) => {
  const id = req.params.id
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(id)
  if (!user) return res.status(404).json(fail('用户不存在'))
  if (user.role === 'admin') return res.status(400).json(fail('不能重置管理员密码'))
  db.prepare('UPDATE users SET password_hash = ? WHERE id = ?').run(hashPassword('123456'), id)
  return res.json(ok(true))
})

/** GET /api/admin/notes/review */
router.get('/notes/review', (_req, res) => {
  const rows = db
    .prepare(
      `
      SELECT
        n.id,
        n.title,
        u.nickname AS author,
        n.updated_at AS submitAt,
        n.status AS rawStatus
      FROM notes n
      LEFT JOIN users u ON u.id = n.author_id
      WHERE n.status IN ('pending', 'published', 'rejected', 'draft')
      ORDER BY
        CASE n.status WHEN 'pending' THEN 0 WHEN 'draft' THEN 1 ELSE 2 END,
        n.updated_at DESC
    `,
    )
    .all()

  return res.json(
    ok(
      rows.map((r) => ({
        id: r.id,
        title: r.title,
        author: r.author || '未知',
        submitAt: r.submitAt,
        status: mapNoteStatus(r.rawStatus),
        rawStatus: r.rawStatus,
      })),
    ),
  )
})

/** POST /api/admin/notes/:id/review */
router.post('/notes/:id/review', (req, res) => {
  const id = req.params.id
  const approve =
    req.body?.approve === true ||
    req.body?.approve === 'true' ||
    String(req.body?.action || '') === 'approve'
  const note = db.prepare('SELECT * FROM notes WHERE id = ?').get(id)
  if (!note) return res.status(404).json(fail('笔记不存在'))
  const status = approve ? 'published' : 'rejected'
  db.prepare('UPDATE notes SET status = ?, updated_at = ? WHERE id = ?').run(
    status,
    new Date().toISOString(),
    id,
  )
  return res.json(ok(true))
})

/** GET /api/admin/dashboard */
router.get('/dashboard', (_req, res) => {
  const userCount = db.prepare('SELECT COUNT(*) AS c FROM users').get().c
  const studentCount = db
    .prepare(`SELECT COUNT(*) AS c FROM users WHERE role = 'student'`)
    .get().c
  const noteCount = db.prepare('SELECT COUNT(*) AS c FROM notes').get().c
  const pendingCount = db
    .prepare(`SELECT COUNT(*) AS c FROM notes WHERE status = 'pending'`)
    .get().c
  const publishedCount = db
    .prepare(`SELECT COUNT(*) AS c FROM notes WHERE status = 'published'`)
    .get().c

  const hotNotes = db
    .prepare(
      `
      SELECT n.id, n.title, n.likes, n.favorites, u.nickname AS author
      FROM notes n
      LEFT JOIN users u ON u.id = n.author_id
      WHERE n.status = 'published'
      ORDER BY (n.likes + n.favorites) DESC
      LIMIT 5
    `,
    )
    .all()

  return res.json(
    ok({
      userCount,
      studentCount,
      noteCount,
      pendingCount,
      publishedCount,
      hotNotes,
    }),
  )
})

export default router
