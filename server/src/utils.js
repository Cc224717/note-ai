import crypto from 'node:crypto'

export function ok(data, message = 'ok') {
  return { code: 0, message, data }
}

export function fail(message, code = 1) {
  return { code, message, data: null }
}

export function hashPassword(password) {
  return crypto.createHash('sha256').update(String(password)).digest('hex')
}

export function makeToken(userId) {
  const payload = Buffer.from(JSON.stringify({ uid: userId, ts: Date.now() })).toString(
    'base64url',
  )
  const sign = crypto.createHmac('sha256', 'noteai-dev-secret').update(payload).digest('base64url')
  return `${payload}.${sign}`
}

export function parseToken(token) {
  if (!token) return null
  const raw = token.startsWith('Bearer ') ? token.slice(7) : token
  const [payload, sign] = raw.split('.')
  if (!payload || !sign) return null
  const expected = crypto
    .createHmac('sha256', 'noteai-dev-secret')
    .update(payload)
    .digest('base64url')
  if (sign !== expected) return null
  try {
    return JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'))
  } catch {
    return null
  }
}

export function mapUser(row) {
  return {
    id: row.id,
    username: row.username,
    nickname: row.nickname,
    avatar: row.avatar,
    role: row.role,
  }
}
