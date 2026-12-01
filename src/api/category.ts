import request, { type ApiResponse } from '@/utils/request'

/** parentId 为空表示一级学科；否则为该学科下的细分主题 */
export interface NoteCategory {
  id: string
  name: string
  description: string
  color: string
  noteCount: number
  parentId: string | null
  createdAt: string
}

export interface CategoryTreeNode extends NoteCategory {
  children: NoteCategory[]
}

export interface SaveCategoryPayload {
  id?: string
  name: string
  description?: string
  color?: string
  /** 为空则创建一级学科；传入学科 id 则创建细分主题 */
  parentId?: string | null
}

export function buildCategoryTree(list: NoteCategory[]): CategoryTreeNode[] {
  const subjects = list.filter((c) => !c.parentId)
  return subjects.map((s) => ({
    ...s,
    children: list.filter((c) => c.parentId === s.id),
  }))
}

export function getSubjects(list: NoteCategory[]) {
  return list.filter((c) => !c.parentId)
}

export function getTopicsBySubject(list: NoteCategory[], subjectId: string) {
  return list.filter((c) => c.parentId === subjectId)
}

export function findCategoryByName(
  list: NoteCategory[],
  name: string,
  parentId: string | null = null,
) {
  return list.find((c) => c.name === name && (c.parentId ?? null) === parentId)
}

/** 扁平分类列表 */
export async function fetchCategoryList() {
  const res = await request.get<any, { data: ApiResponse<NoteCategory[]> }>('/categories')
  return res.data
}

/** 学科树（学科 + 细分） */
export async function fetchCategoryTree() {
  const res = await request.get<any, { data: ApiResponse<CategoryTreeNode[]> }>('/categories/tree')
  return res.data
}

/** 新建或更新（学科 / 细分） */
export async function saveCategoryApi(payload: SaveCategoryPayload) {
  const res = await request.post<any, { data: ApiResponse<NoteCategory> }>('/categories', payload)
  return res.data
}

/** 在指定学科下按名称确保细分存在（编辑器快速新建） */
export async function ensureTopicApi(subjectId: string, topicName: string) {
  const res = await request.post<any, { data: ApiResponse<NoteCategory> }>(
    '/categories/ensure-topic',
    { subjectId, topicName },
  )
  return res.data
}

/** 删除：有子细分或有笔记时拦截 */
export async function deleteCategoryApi(id: string) {
  const res = await request.delete<any, { data: ApiResponse<boolean> }>(`/categories/${id}`)
  return res.data
}
