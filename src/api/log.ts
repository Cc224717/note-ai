import request, { type ApiResponse } from '@/utils/request'

export interface OperationLogRow {
  id: number
  traceId: string | null
  userId: string | null
  username: string
  role: string | null
  module: string
  action: string
  opType: string
  httpMethod: string | null
  uri: string | null
  queryString: string | null
  targetId: string | null
  handler: string | null
  params?: string | null
  resultSummary: string | null
  success: boolean
  resultCode: number | null
  errorMessage: string | null
  errorStack?: string | null
  ip: string | null
  userAgent: string | null
  costMs: number
  createdAt: string
}

export interface OperationLogQuery {
  page?: number
  pageSize?: number
  keyword?: string
  module?: string
  opType?: string
  success?: boolean | ''
  username?: string
  ip?: string
  traceId?: string
  /** yyyy-MM-dd HH:mm:ss */
  startTime?: string
  endTime?: string
}

export interface OperationLogPage {
  list: OperationLogRow[]
  total: number
  page: number
  pageSize: number
}

export interface LogOptions {
  modules: string[]
  types: { value: string; label: string }[]
}

export interface NameValue {
  name: string
  value: number
}

export interface LogStats {
  total: number
  todayCount: number
  todayFailed: number
  rangeCount: number
  rangeFailed: number
  activeUsers: number
  avgCostMs: number
  byModule: NameValue[]
  byType: NameValue[]
  topUsers: NameValue[]
  slowest: {
    id: number
    opType: string
    module: string
    action: string
    username: string
    costMs: number
    createdAt: string
  }[]
  trend: { date: string; total: number; failed: number }[]
  queueSize: number
  dropped: number
  days: number
}

export interface LogFileInfo {
  name: string
  description: string
  size: number
  modifiedAt: string
}

export interface LogTail {
  name: string
  size: number
  truncated: boolean
  lines: string[]
}

/** 去掉空值，避免把 '' 当成过滤条件传给后端 */
function clean(params: Record<string, unknown>) {
  const out: Record<string, unknown> = {}
  Object.entries(params).forEach(([k, v]) => {
    if (v !== '' && v !== undefined && v !== null) out[k] = v
  })
  return out
}

export async function fetchOperationLogs(query: OperationLogQuery) {
  const res = await request.get<any, { data: ApiResponse<OperationLogPage> }>('/admin/logs', {
    params: clean({ ...query }),
  })
  return res.data
}

export async function fetchOperationLogDetail(id: number) {
  const res = await request.get<any, { data: ApiResponse<OperationLogRow> }>(`/admin/logs/${id}`)
  return res.data
}

export async function fetchLogOptions() {
  const res = await request.get<any, { data: ApiResponse<LogOptions> }>('/admin/logs/options')
  return res.data
}

export async function fetchLogStats(days = 7) {
  const res = await request.get<any, { data: ApiResponse<LogStats> }>('/admin/logs/stats', {
    params: { days },
  })
  return res.data
}

export async function cleanOperationLogs(days: number) {
  const res = await request.delete<any, { data: ApiResponse<{ deleted: number; days: number }> }>(
    '/admin/logs/clean',
    { params: { days } },
  )
  return res.data
}

export async function fetchLogFiles() {
  const res = await request.get<any, { data: ApiResponse<LogFileInfo[]> }>('/admin/logs/files')
  return res.data
}

export async function fetchLogTail(
  name: string,
  params: { lines?: number; keyword?: string; level?: string },
) {
  const res = await request.get<any, { data: ApiResponse<LogTail> }>(
    `/admin/logs/files/${encodeURIComponent(name)}/tail`,
    { params: clean({ ...params }) },
  )
  return res.data
}

/** 通过 axios 下载（需要携带 Authorization），再触发浏览器保存 */
async function downloadBlob(url: string, params: Record<string, unknown>, fallbackName: string) {
  const res = await request.get(url, { params: clean(params), responseType: 'blob' })
  const blob: Blob = res.data
  // 后端出错时返回 JSON，blob 里是错误信息
  if (blob.type.includes('application/json')) {
    const text = await blob.text()
    throw new Error(JSON.parse(text).message || '下载失败')
  }
  const disposition: string = res.headers?.['content-disposition'] || ''
  const match = /filename="?([^";]+)"?/i.exec(disposition)
  const filename = match ? decodeURIComponent(match[1]) : fallbackName
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = filename
  link.click()
  URL.revokeObjectURL(link.href)
}

export function exportOperationLogs(query: OperationLogQuery) {
  const { page, pageSize, ...rest } = query
  void page
  void pageSize
  return downloadBlob('/admin/logs/export', rest, 'operation-logs.csv')
}

export function downloadLogFile(name: string) {
  return downloadBlob(`/admin/logs/files/${encodeURIComponent(name)}/download`, {}, name)
}
