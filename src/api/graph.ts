import request, { type ApiResponse } from '@/utils/request'

/** 参考 StudyAI KG：Graph / Section / Concept */
export type GraphNodeLabel = 'Graph' | 'Section' | 'Concept'

export interface GraphNode {
  id: string
  name: string
  label: GraphNodeLabel
  level: number
  desc?: string
  noteId?: string | null
}

export interface GraphLink {
  id: string
  source: string
  target: string
  relation: string
}

export interface GraphMeta {
  title: string
  description: string
  subject: string
  topic: string
  noteId: string | null
  noteTitle: string
  tags: string[]
  source: string
}

export interface GraphData {
  meta: GraphMeta
  nodes: GraphNode[]
  links: GraphLink[]
}

export interface GraphNoteOption {
  id: string
  title: string
  summary: string
  subject: string
  topic: string
  subjectId: string
  topicId: string
  updatedAt: string
  tags: string[]
}

export async function fetchGraphNoteOptions() {
  const res = await request.get<any, { data: ApiResponse<GraphNoteOption[]> }>('/graph/notes')
  return res.data
}

export async function fetchGraphData(params?: { noteId?: string; topicId?: string }) {
  const res = await request.get<any, { data: ApiResponse<GraphData> }>('/graph', { params })
  return res.data
}

export async function regenerateGraphData(payload: { noteId?: string; topicId?: string }) {
  const res = await request.post<any, { data: ApiResponse<GraphData> }>('/graph/regenerate', payload)
  return res.data
}
