import db from '../db.js'
import { fail, mapUser, parseToken } from '../utils.js'

export function optionalAuth(req, _res, next) {
  const parsed = parseToken(req.headers.authorization)
  if (parsed?.uid) {
    const user = db.prepare('SELECT * FROM users WHERE id = ?').get(parsed.uid)
    if (user) req.user = mapUser(user)
  }
  next()
}

export function requireAuth(req, res, next) {
  const parsed = parseToken(req.headers.authorization)
  if (!parsed?.uid) {
    return res.status(401).json(fail('未登录或登录已过期', 401))
  }
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(parsed.uid)
  if (!user) {
    return res.status(401).json(fail('用户不存在', 401))
  }
  req.user = mapUser(user)
  next()
}
