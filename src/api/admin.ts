import request, { type ApiResponse } from '@/utils/request'
import type { NoteItem } from '@/api/note'

export interface AdminUserRow {
  id: string
  username: string
  nickname: string
  avatar: string
  role: string
  status: string
  createdAt: string
  noteCount: number
}

export interface AdminReviewRow {
  id: string
  title: string
  summary?: string
  author: string
  subject?: string
  topic?: string
  submitAt: string
  status: string
  rawStatus: string
  rejectReason?: string
}

export interface AdminPageResult<T> {
  list: T[]
  total: number
  page: number
  pageSize: number
}

export interface AdminUserQuery {
  page?: number
  pageSize?: number
  keyword?: string
  role?: string
  status?: string
}

export interface AdminReviewQuery {
  page?: number
  pageSize?: number
  status?: string
  keyword?: string
}

export interface AdminDashboardData {
  userCount: number
  studentCount: number
  noteCount: number
  pendingCount: number
  publishedCount: number
  rejectedCount: number
  offlineCount?: number
  trend?: {
    days: string[]
    newUsers: number[]
    newNotes: number[]
  }
  categoryStats?: Array<{ name: string; value: number }>
  hotNotes?: Array<NoteItem & { hotScore?: number }>
  redisWarning?: string
}

export interface AdminNoteDetail extends NoteItem {
  statusLabel?: string
  rejectReason?: string
  status?: string
}

/** 兼容旧版「直接返回数组」与新版「{ list, total, page, pageSize }」 */
function normalizePage<T>(
  payload: unknown,
  page: number,
  pageSize: number,
  legacyFilter?: (rows: T[]) => T[],
): AdminPageResult<T> {
  if (Array.isArray(payload)) {
    const all = legacyFilter ? legacyFilter(payload as T[]) : (payload as T[])
    const from = Math.max(0, (page - 1) * pageSize)
    return {
      list: all.slice(from, from + pageSize),
      total: all.length,
      page,
      pageSize,
    }
  }
  const obj = (payload || {}) as Partial<AdminPageResult<T>>
  return {
    list: obj.list || [],
    total: Number(obj.total ?? 0),
    page: Number(obj.page ?? page),
    pageSize: Number(obj.pageSize ?? pageSize),
  }
}

export async function fetchAdminUsers(params: AdminUserQuery = {}) {
  const page = params.page ?? 1
  const pageSize = params.pageSize ?? 10
  const res = await request.get<any, { data: ApiResponse<unknown> }>('/admin/users', {
    params: {
      page,
      pageSize,
      keyword: params.keyword || undefined,
      role: params.role || undefined,
      status: params.status || undefined,
    },
  })
  return {
    ...res.data,
    data: normalizePage<AdminUserRow>(res.data.data, page, pageSize, (rows) => {
      const kw = (params.keyword || '').trim().toLowerCase()
      return rows.filter((u) => {
        if (params.role && u.role !== params.role) return false
        if (params.status && u.status !== params.status) return false
        if (!kw) return true
        return (
          u.id.toLowerCase().includes(kw) ||
          u.nickname.toLowerCase().includes(kw) ||
          u.username.toLowerCase().includes(kw)
        )
      })
    }),
  } as ApiResponse<AdminPageResult<AdminUserRow>>
}

export async function updateAdminUserStatus(id: string, status: 'normal' | 'disabled') {
  const res = await request.put<any, { data: ApiResponse<boolean> }>(`/admin/users/${id}/status`, {
    status,
  })
  return res.data
}

export async function resetAdminUserPassword(id: string) {
  const res = await request.post<any, { data: ApiResponse<boolean> }>(
    `/admin/users/${id}/reset-password`,
  )
  return res.data
}

export async function fetchAdminReviewList(params: AdminReviewQuery = {}) {
  const page = params.page ?? 1
  const pageSize = params.pageSize ?? 10
  const res = await request.get<any, { data: ApiResponse<unknown> }>('/admin/notes/review', {
    params: {
      page,
      pageSize,
      status: params.status || undefined,
      keyword: params.keyword || undefined,
    },
  })
  return {
    ...res.data,
    data: normalizePage<AdminReviewRow>(res.data.data, page, pageSize, (rows) => {
      const kw = (params.keyword || '').trim().toLowerCase()
      return rows.filter((r) => {
        if (params.status && r.rawStatus !== params.status) return false
        if (!kw) return true
        return (
          r.title.toLowerCase().includes(kw) ||
          (r.author || '').toLowerCase().includes(kw)
        )
      })
    }),
  } as ApiResponse<AdminPageResult<AdminReviewRow>>
}

export async function fetchAdminNoteDetail(id: string) {
  // 复用已有学生端详情接口（管理员 canView 可读），避免依赖未重启的 /admin/notes/{id}
  const res = await request.get<any, { data: ApiResponse<AdminNoteDetail> }>(`/notes/${id}`)
  return res.data
}

export async function reviewAdminNote(id: string, approve: boolean, reason?: string) {
  const res = await request.post<any, { data: ApiResponse<boolean> }>(
    `/admin/notes/${id}/review`,
    { approve, reason },
  )
  return res.data
}

export async function takeDownAdminNote(id: string, reason?: string) {
  const res = await request.post<any, { data: ApiResponse<boolean> }>(
    `/admin/notes/${id}/offline`,
    { reason },
  )
  return res.data
}

export async function fetchAdminDashboard() {
  const res = await request.get<any, { data: ApiResponse<AdminDashboardData> }>(
    '/admin/dashboard',
  )
  return res.data
}
