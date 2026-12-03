import request, { type ApiResponse } from '@/utils/request'

export interface NoteItem {
  id: string
  title: string
  summary: string
  cover: string
  tags: string[]
  author: {
    name: string
    avatar: string
  }
  likes: number
  favorites: number
  /** Redis 浏览量 */
  views?: number
  /** 当前用户是否已点赞 */
  liked?: boolean
  /** 当前用户是否已收藏 */
  favorited?: boolean
  /** 一级学科 */
  subject: string
  /** 学科下的细分主题 */
  topic: string
  isPublic: boolean
  /** draft / pending / published / rejected / offline */
  status?: string
  /** 驳回或下架理由（学生可见） */
  rejectReason?: string
  content: string
  createdAt: string
}

export interface NoteListParams {
  page: number
  pageSize: number
  keyword?: string
  subject?: string
  topic?: string
  mine?: boolean
}

export interface NoteListResult {
  list: NoteItem[]
  total: number
  page: number
  pageSize: number
}

export interface SaveNotePayload {
  id?: string
  title: string
  subject: string
  topic: string
  tags: string[]
  isPublic: boolean
  content: string
  status: 'draft' | 'published'
  cover?: string
}

export function noteCategoryLabel(note: Pick<NoteItem, 'subject' | 'topic'>) {
  return note.topic ? `${note.subject} / ${note.topic}` : note.subject
}

/** 笔记列表（支持搜索、学科/细分筛选与分页） */
export async function fetchNoteList(params: NoteListParams) {
  const res = await request.get<any, { data: ApiResponse<NoteListResult> }>('/notes', {
    params: {
      page: params.page,
      pageSize: params.pageSize,
      keyword: params.keyword || undefined,
      subject: params.subject || undefined,
      topic: params.topic || undefined,
      mine: params.mine ? 1 : undefined,
    },
  })
  return res.data
}

/** 笔记详情 */
export async function fetchNoteDetail(id: string) {
  const res = await request.get<any, { data: ApiResponse<NoteItem> }>(`/notes/${id}`)
  return res.data
}

/** 保存/发布笔记 */
export async function saveNoteApi(payload: SaveNotePayload) {
  const res = await request.post<any, { data: ApiResponse<{ id: string; status: string }> }>(
    '/notes',
    payload,
  )
  return res.data
}

/** 点赞 / 取消点赞 */
export async function toggleNoteLike(id: string) {
  const res = await request.post<
    any,
    { data: ApiResponse<{ liked: boolean; likes: number; views?: number }> }
  >(`/notes/${id}/like`)
  return res.data
}

/** 收藏 / 取消收藏 */
export async function toggleNoteFavorite(id: string) {
  const res = await request.post<
    any,
    { data: ApiResponse<{ favorited: boolean; favorites: number; views?: number }> }
  >(`/notes/${id}/favorite`)
  return res.data
}

/** AI 总结文案 */
export async function fetchAiSummary(noteId?: string) {
  if (!noteId) {
    return {
      code: 0,
      message: 'ok',
      data: {
        summary:
          '建议先抓住核心定义，再结合例题或案例巩固，最后整理可迁移的方法要点，便于纳入知识图谱。',
      },
    }
  }
  const res = await request.get<any, { data: ApiResponse<{ summary: string }> }>(
    `/notes/${noteId}/ai-summary`,
  )
  return res.data
}
