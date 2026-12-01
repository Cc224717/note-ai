import { Router } from 'express'
import { v4 as uuidv4 } from 'uuid'
import db from '../db.js'
import { requireAuth } from '../middleware/auth.js'
import { fail, hashPassword, makeToken, mapUser, ok } from '../utils.js'

const router = Router()

router.post('/login', (req, res) => {
  const username = String(req.body?.username || '').trim()
  const password = String(req.body?.password || '')
  if (!username || !password) {
    return res.status(400).json(fail('账号或密码不能为空'))
  }

  const user = db.prepare('SELECT * FROM users WHERE username = ?').get(username)
  if (!user || user.password_hash !== hashPassword(password)) {
    return res.status(400).json(fail('账号或密码错误'))
  }
  if (user.status === 'disabled') {
    return res.status(403).json(fail('账号已被禁用', 403))
  }

  return res.json(
    ok({
      token: makeToken(user.id),
      userInfo: mapUser(user),
    }),
  )
})

router.post('/register', (req, res) => {
  const username = String(req.body?.username || '').trim()
  const password = String(req.body?.password || '')
  const nickname = String(req.body?.nickname || username).trim() || username

  if (username.length < 3) {
    return res.status(400).json(fail('账号至少 3 位'))
  }
  if (password.length < 6) {
    return res.status(400).json(fail('密码至少 6 位'))
  }

  const existed = db.prepare('SELECT id FROM users WHERE username = ?').get(username)
  if (existed) {
    return res.status(400).json(fail('账号已存在'))
  }

  const role = /admin/i.test(username) ? 'admin' : 'student'
  const id = `u-${uuidv4().slice(0, 8)}`
  const avatar = `https://api.dicebear.com/7.x/avataaars/svg?seed=${encodeURIComponent(username)}`
  const createdAt = new Date().toISOString()

  db.prepare(`
    INSERT INTO users (id, username, password_hash, nickname, avatar, role, created_at)
    VALUES (?, ?, ?, ?, ?, ?, ?)
  `).run(id, username, hashPassword(password), nickname, avatar, role, createdAt)

  const user = { id, username, nickname, avatar, role }
  return res.json(
    ok({
      token: makeToken(id),
      userInfo: user,
    }),
  )
})

/** 更新当前用户昵称与头像（学生 / 管理员均可） */
router.put('/profile', requireAuth, (req, res) => {
  const nickname = String(req.body?.nickname || '').trim()
  const avatar = String(req.body?.avatar || '').trim()

  if (!nickname) {
    return res.status(400).json(fail('昵称不能为空'))
  }
  if (nickname.length > 32) {
    return res.status(400).json(fail('昵称最多 32 个字符'))
  }
  if (!avatar) {
    return res.status(400).json(fail('请选择头像'))
  }
  if (avatar.length > 500) {
    return res.status(400).json(fail('头像地址过长'))
  }

  db.prepare('UPDATE users SET nickname = ?, avatar = ? WHERE id = ?').run(
    nickname,
    avatar,
    req.user.id,
  )

  const row = db.prepare('SELECT * FROM users WHERE id = ?').get(req.user.id)
  return res.json(ok(mapUser(row), '资料已更新'))
})

export default router
