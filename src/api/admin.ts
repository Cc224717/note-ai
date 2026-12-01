import request, { type ApiResponse } from '@/utils/request'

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
  author: string
  submitAt: string
  status: string
  rawStatus: string
}

export async function fetchAdminUsers() {
  const res = await request.get<any, { data: ApiResponse<AdminUserRow[]> }>('/admin/users')
  return res.data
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

export async function fetchAdminReviewList() {
  const res = await request.get<any, { data: ApiResponse<AdminReviewRow[]> }>(
    '/admin/notes/review',
  )
  return res.data
}

export async function reviewAdminNote(id: string, approve: boolean) {
  const res = await request.post<any, { data: ApiResponse<boolean> }>(
    `/admin/notes/${id}/review`,
    { approve },
  )
  return res.data
}

export async function fetchAdminDashboard() {
  const res = await request.get<any, { data: ApiResponse<Record<string, any>> }>(
    '/admin/dashboard',
  )
  return res.data
}
