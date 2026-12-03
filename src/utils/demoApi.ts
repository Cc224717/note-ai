import type { InternalAxiosRequestConfig } from 'axios'
import type { ApiResponse } from '@/utils/request'
import { delay } from '@/utils/mock'
import {
  DEMO_USERS,
  demoCategories,
  demoNotes,
  getDemoCategoryTree,
  getDemoGraphData,
  getDemoGraphOptions,
  demoAdminUsers,
  getDemoAdminUsers,
  getDemoReviewRows,
  getDemoDashboard,
  getDemoLogs,
  getDemoLogOptions,
  getDemoLogStats,
  getDemoLogFiles,
} from '@/utils/demoData'
import type { NoteItem } from '@/api/note'
import type { UserInfo } from '@/api/auth'

function ok<T>(data: T, message = 'ok'): ApiResponse<T> {
  return { code: 0, message, data }
}

function fail(message: string, code = 1): ApiResponse<null> {
  return { code, message, data: null }
}

function pathOf(config: InternalAxiosRequestConfig) {
  const raw = String(config.url || '')
  // url 可能是 /auth/login 或完整绝对地址
  try {
    if (/^https?:/i.test(raw)) {
      return new URL(raw).pathname.replace(/^\/api/, '') || '/'
    }
  } catch {
    /* ignore */
  }
  return raw.split('?')[0].replace(/^\/api/, '') || '/'
}

function paramsOf(config: InternalAxiosRequestConfig): Record<string, any> {
  const p = config.params || {}
  // 也可能写在 url query 上
  const raw = String(config.url || '')
  const qIdx = raw.indexOf('?')
  if (qIdx < 0) return { ...p }
  const qs = new URLSearchParams(raw.slice(qIdx + 1))
  const fromUrl: Record<string, string> = {}
  qs.forEach((v, k) => {
    fromUrl[k] = v
  })
  return { ...fromUrl, ...p }
}

function bodyOf(config: InternalAxiosRequestConfig): any {
  const data = config.data
  if (data == null) return {}
  if (typeof data === 'string') {
    try {
      return JSON.parse(data)
    } catch {
      return {}
    }
  }
  if (typeof FormData !== 'undefined' && data instanceof FormData) {
    const obj: Record<string, any> = {}
    data.forEach((v, k) => {
      obj[k] = v
    })
    return obj
  }
  return data
}

function currentUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem('userInfo')
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

function pageSlice<T>(list: T[], page: number, pageSize: number) {
  const rawPage = Number(page)
  const rawSize = Number(pageSize)
  const p = Number.isFinite(rawPage) && rawPage > 0 ? Math.floor(rawPage) : 1
  const size = Number.isFinite(rawSize) && rawSize > 0 ? Math.floor(rawSize) : 10
  const from = (p - 1) * size
  return {
    list: list.slice(from, from + size),
    total: list.length,
    page: p,
    pageSize: size,
  }
}

function filterNotes(params: Record<string, any>): NoteItem[] {
  const keyword = String(params.keyword || '').trim().toLowerCase()
  const subject = String(params.subject || '').trim()
  const topic = String(params.topic || '').trim()
  const mine = params.mine === 1 || params.mine === '1' || params.mine === true
  const user = currentUser()
  let list = [...demoNotes]

  // 广场默认只看已发布公开；「我的」看自己全部
  if (mine) {
    list = list.filter((n) => {
      if (!user) return false
      // 演示数据里 Alice 为作者名 Alice；admin 不看学生「我的」
      return n.author.name === user.nickname || n.author.name === user.username
    })
  } else {
    list = list.filter((n) => n.isPublic && n.status === 'published')
  }

  if (subject) list = list.filter((n) => n.subject === subject)
  if (topic) list = list.filter((n) => n.topic === topic)
  if (keyword) {
    list = list.filter(
      (n) =>
        n.title.toLowerCase().includes(keyword) ||
        n.summary.toLowerCase().includes(keyword) ||
        n.tags.some((t) => t.toLowerCase().includes(keyword)),
    )
  }
  return list
}

/** 演示模式：根据 axios 配置返回假响应；返回 null 表示不接管 */
export async function resolveDemoRequest(
  config: InternalAxiosRequestConfig,
): Promise<ApiResponse<any> | null> {
  if (config.responseType === 'blob') {
    // 导出类接口：给一个空文本 blob 由上层处理
    return ok({ __demoBlob: true })
  }

  await delay(180)

  const method = String(config.method || 'get').toLowerCase()
  const path = pathOf(config)
  const params = paramsOf(config)
  const body = bodyOf(config)

  // ---- auth ----
  if (method === 'post' && path === '/auth/login') {
    const username = String(body.username || '').trim()
    const password = String(body.password || '')
    const account = DEMO_USERS[username]
    if (!account || account.password !== password) {
      return fail('账号或密码错误（演示账号：admin / alice，密码 123456）')
    }
    return ok({
      token: `demo-token-${account.userInfo.id}`,
      userInfo: { ...account.userInfo },
    })
  }

  if (method === 'post' && path === '/auth/register') {
    return fail('在线演示站不支持注册，请使用演示账号或本地启动后端')
  }

  if (method === 'post' && path === '/auth/logout') {
    return ok(true)
  }

  if (method === 'put' && path === '/auth/profile') {
    const user = currentUser()
    if (!user) return fail('未登录', 401)
    const next = {
      ...user,
      nickname: String(body.nickname || user.nickname),
      avatar: String(body.avatar || user.avatar),
    }
    return ok(next)
  }

  // ---- categories ----
  if (method === 'get' && path === '/categories') {
    return ok(demoCategories)
  }
  if (method === 'get' && path === '/categories/tree') {
    return ok(getDemoCategoryTree())
  }
  if (method === 'post' && (path === '/categories' || path === '/categories/ensure-topic')) {
    return fail('在线演示为只读模式，分类改动请在本地后端体验')
  }
  if (method === 'delete' && path.startsWith('/categories/')) {
    return fail('在线演示为只读模式，分类改动请在本地后端体验')
  }

  // ---- notes ----
  if (method === 'get' && path === '/notes') {
    const list = filterNotes(params)
    return ok(pageSlice(list, params.page, params.pageSize))
  }

  const noteMatch = path.match(/^\/notes\/([^/]+)$/)
  if (method === 'get' && noteMatch) {
    const note = demoNotes.find((n) => n.id === noteMatch[1])
    if (!note) return fail('笔记不存在', 404)
    note.views = (note.views || 0) + 1
    return ok({ ...note })
  }

  if (method === 'post' && path === '/notes') {
    return fail('在线演示为只读模式，写笔记请在本地启动后端')
  }

  const likeMatch = path.match(/^\/notes\/([^/]+)\/like$/)
  if (method === 'post' && likeMatch) {
    const note = demoNotes.find((n) => n.id === likeMatch[1])
    if (!note) return fail('笔记不存在', 404)
    note.liked = !note.liked
    note.likes = Math.max(0, note.likes + (note.liked ? 1 : -1))
    return ok({ liked: note.liked, likes: note.likes, views: note.views })
  }

  const favMatch = path.match(/^\/notes\/([^/]+)\/favorite$/)
  if (method === 'post' && favMatch) {
    const note = demoNotes.find((n) => n.id === favMatch[1])
    if (!note) return fail('笔记不存在', 404)
    note.favorited = !note.favorited
    note.favorites = Math.max(0, note.favorites + (note.favorited ? 1 : -1))
    return ok({ favorited: note.favorited, favorites: note.favorites, views: note.views })
  }

  const summaryMatch = path.match(/^\/notes\/([^/]+)\/ai-summary$/)
  if (method === 'get' && summaryMatch) {
    const note = demoNotes.find((n) => n.id === summaryMatch[1])
    return ok({
      summary: note
        ? `【演示摘要】${note.title}：${note.summary} 建议结合例题巩固，并整理进知识图谱。`
        : '演示摘要：先抓核心定义，再练题，最后沉淀到图谱。',
    })
  }

  // ---- graph ----
  if (method === 'get' && path === '/graph/notes') {
    return ok(getDemoGraphOptions())
  }
  if (method === 'get' && path === '/graph') {
    return ok(getDemoGraphData(params.noteId))
  }
  if (method === 'post' && path === '/graph/regenerate') {
    return ok(getDemoGraphData(body.noteId || params.noteId))
  }

  // ---- agent ----
  if (method === 'post' && path === '/agent/chat') {
    const msg = String(body.message || '')
    return ok({
      reply: `（在线演示）已收到：「${msg.slice(0, 80)}」。完整 AI 能力请本地启动 Spring Boot 后端。`,
      sources: demoNotes.slice(0, 2).map((n) => ({
        id: n.id,
        title: n.title,
        subject: n.subject,
        topic: n.topic,
        summary: n.summary,
      })),
      sessionId: body.sessionId || `demo-session-${Date.now()}`,
      source: 'fallback' as const,
    })
  }

  // ---- upload ----
  if (method === 'post' && path === '/upload') {
    return ok({
      url: 'https://placehold.co/600x360/94a3b8/ffffff?text=Demo+Cover',
    })
  }

  // ---- admin ----
  if (method === 'get' && path === '/admin/dashboard') {
    return ok(getDemoDashboard())
  }
  if (method === 'get' && path === '/admin/users') {
    let rows = getDemoAdminUsers()
    const kw = String(params.keyword || '').trim().toLowerCase()
    if (params.role) rows = rows.filter((u) => u.role === params.role)
    if (params.status) rows = rows.filter((u) => u.status === params.status)
    if (kw) {
      rows = rows.filter(
        (u) =>
          u.username.toLowerCase().includes(kw) ||
          u.nickname.toLowerCase().includes(kw) ||
          u.id.toLowerCase().includes(kw),
      )
    }
    return ok(pageSlice(rows, params.page, params.pageSize))
  }
  const userStatusMatch = path.match(/^\/admin\/users\/([^/]+)\/status$/)
  if (method === 'put' && userStatusMatch) {
    const user = demoAdminUsers.find((u) => u.id === userStatusMatch[1])
    if (!user) return fail('用户不存在', 404)
    if (user.role === 'admin') return fail('不能禁用管理员账号')
    user.status = body.status === 'disabled' ? 'disabled' : 'normal'
    return ok(true, '演示环境已更新用户状态（仅本地内存）')
  }
  if (method === 'post' && /\/admin\/users\/[^/]+\/reset-password$/.test(path)) {
    return ok(true, '演示环境已模拟重置密码为 123456')
  }
  if (method === 'get' && path === '/admin/notes/review') {
    let rows = getDemoReviewRows()
    const kw = String(params.keyword || '').trim().toLowerCase()
    if (params.status) rows = rows.filter((r) => r.rawStatus === params.status)
    if (kw) {
      rows = rows.filter(
        (r) =>
          r.title.toLowerCase().includes(kw) || (r.author || '').toLowerCase().includes(kw),
      )
    }
    return ok(pageSlice(rows, params.page, params.pageSize))
  }
  const reviewMatch = path.match(/^\/admin\/notes\/([^/]+)\/review$/)
  if (method === 'post' && reviewMatch) {
    const note = demoNotes.find((n) => n.id === reviewMatch[1])
    if (!note) return fail('笔记不存在', 404)
    if (body.approve) {
      note.status = 'published'
      note.rejectReason = undefined
    } else {
      note.status = 'rejected'
      note.rejectReason = String(body.reason || '演示驳回')
    }
    return ok(true)
  }
  const offlineMatch = path.match(/^\/admin\/notes\/([^/]+)\/offline$/)
  if (method === 'post' && offlineMatch) {
    const note = demoNotes.find((n) => n.id === offlineMatch[1])
    if (!note) return fail('笔记不存在', 404)
    note.status = 'offline'
    note.rejectReason = String(body.reason || '演示下架')
    return ok(true)
  }

  // ---- logs ----
  if (method === 'get' && path === '/admin/logs/options') {
    return ok(getDemoLogOptions())
  }
  if (method === 'get' && path === '/admin/logs/stats') {
    return ok(getDemoLogStats())
  }
  if (method === 'get' && path === '/admin/logs/files') {
    return ok(getDemoLogFiles())
  }
  if (method === 'get' && /\/admin\/logs\/files\/.+\/tail$/.test(path)) {
    return ok({
      name: 'noteai-demo.log',
      size: 2048,
      truncated: false,
      lines: [
        '[demo] NoteAI online demo mode',
        '[demo] login alice success',
        '[demo] fetch notes ok',
      ],
    })
  }
  if (method === 'get' && path.startsWith('/admin/logs/') && path !== '/admin/logs/') {
    const id = path.replace('/admin/logs/', '')
    const num = Number(id)
    const row = getDemoLogs().find((l) => l.id === num)
    if (row) return ok(row)
  }
  if (method === 'get' && path === '/admin/logs') {
    return ok(pageSlice(getDemoLogs(), params.page || 1, params.pageSize || 10))
  }
  if (method === 'delete' && path === '/admin/logs') {
    return fail('在线演示为只读模式')
  }

  if (method === 'get' && path === '/health') {
    return ok({ status: 'demo' })
  }

  // 未匹配到的接口：返回友好失败，避免真打到 GitHub Pages 出 405
  return fail(`在线演示暂未覆盖该接口：${method.toUpperCase()} ${path}`)
}

/** 演示流式智能体：模拟 SSE 打字效果 */
export async function demoStreamAgent(
  payload: { message: string; sessionId?: string; mode?: string },
  handlers: {
    onMeta?: (meta: { sources: any[]; sessionId: string; mode: string }) => void
    onDelta?: (delta: string) => void
    onDone?: (sessionId: string) => void
    onError?: (err: Error) => void
  },
) {
  try {
    const sessionId = payload.sessionId || `demo-session-${Date.now()}`
    const mode = payload.mode || 'chat'
    handlers.onMeta?.({
      sources: demoNotes.slice(0, 2).map((n) => ({
        id: n.id,
        title: n.title,
        subject: n.subject,
        topic: n.topic,
        summary: n.summary,
      })),
      sessionId,
      mode,
    })
    const text =
      `（在线演示回复）你问的是「${String(payload.message || '').slice(0, 60)}」。` +
      '当前页面跑在 GitHub Pages 静态站，AI 为前端模拟输出；' +
      '本地启动 Spring Boot 后即可对接真实大模型与笔记检索。'
    for (const ch of text) {
      handlers.onDelta?.(ch)
      await delay(12)
    }
    handlers.onDone?.(sessionId)
  } catch (e) {
    handlers.onError?.(e instanceof Error ? e : new Error(String(e)))
  }
}
