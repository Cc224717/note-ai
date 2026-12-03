import request, { type ApiResponse } from '@/utils/request'

export interface AgentSourceRef {
  id: string
  title: string
  subject: string
  topic: string
  summary: string
}

/** chat 问答 / outline 复习提纲 / quiz 练习题 */
export type AgentMode = 'chat' | 'outline' | 'quiz'

export interface AgentChatPayload {
  message: string
  noteId?: string
  sessionId?: string
  mode?: AgentMode
}

export interface AgentChatResult {
  reply: string
  sources: AgentSourceRef[]
  sessionId: string
  /** spring-ai 走大模型；fallback 为本地规则降级 */
  source: 'spring-ai' | 'fallback'
}

/** 智能体对话（非流式，兼容保留） */
export async function chatAgent(payload: AgentChatPayload) {
  const res = await request.post<any, { data: ApiResponse<AgentChatResult> }>(
    '/agent/chat',
    payload,
  )
  return res.data
}

export interface StreamHandlers {
  /** 首条 meta：来源、会话、模式 */
  onMeta?: (meta: { sources: AgentSourceRef[]; sessionId: string; mode: string }) => void
  /** 增量文本片段 */
  onDelta?: (delta: string) => void
  /** 结束 */
  onDone?: (sessionId: string) => void
  onError?: (err: Error) => void
}

/** 解析 SSE 文本帧 */
function parseSSE(buffer: string): { events: { event: string; data: string }[]; rest: string } {
  const events: { event: string; data: string }[] = []
  let rest = buffer
  let idx: number
  while ((idx = rest.indexOf('\n\n')) >= 0) {
    const frame = rest.slice(0, idx)
    rest = rest.slice(idx + 2)
    let event = 'message'
    const dataLines: string[] = []
    for (const line of frame.split('\n')) {
      if (line.startsWith('event:')) event = line.slice(6).trim()
      else if (line.startsWith('data:')) dataLines.push(line.slice(5).trim())
    }
    if (dataLines.length) events.push({ event, data: dataLines.join('\n') })
  }
  return { events, rest }
}

/** 智能体流式对话（SSE） */
export async function streamAgent(payload: AgentChatPayload, handlers: StreamHandlers) {
  const { shouldUseDemoApi } = await import('@/utils/demoMode')
  if (shouldUseDemoApi()) {
    const { demoStreamAgent } = await import('@/utils/demoApi')
    return demoStreamAgent(payload, handlers)
  }

  const baseURL = request.defaults.baseURL || '/api'
  try {
    const resp = await fetch(`${baseURL}/agent/chat/stream`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    if (!resp.ok || !resp.body) {
      throw new Error(`流式请求失败：${resp.status}`)
    }
    const reader = resp.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''
    let sessionId = payload.sessionId || ''

    for (;;) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const { events, rest } = parseSSE(buffer)
      buffer = rest
      for (const ev of events) {
        let parsed: any = {}
        try {
          parsed = ev.data ? JSON.parse(ev.data) : {}
        } catch {
          parsed = {}
        }
        if (ev.event === 'meta') {
          sessionId = parsed.sessionId || sessionId
          handlers.onMeta?.({
            sources: parsed.sources || [],
            sessionId,
            mode: parsed.mode || 'chat',
          })
        } else if (ev.event === 'message') {
          if (parsed.sessionId) sessionId = parsed.sessionId
          handlers.onDelta?.(parsed.delta || '')
        } else if (ev.event === 'done') {
          sessionId = parsed.sessionId || sessionId
        }
      }
    }
    handlers.onDone?.(sessionId)
  } catch (err) {
    handlers.onError?.(err instanceof Error ? err : new Error(String(err)))
  }
}
