<template>
  <div
    class="ai-agent"
    :class="{ dragging }"
    :style="agentStyle"
    @mouseenter="hovering = true"
    @mouseleave="hovering = false"
  >
    <div
      class="fab-wrap"
      @pointerdown="onPointerDown"
      @click="onFabClick"
    >
      <transition name="tip-fade">
        <div v-if="hovering && !drawer && !dragging" class="fab-tip">
          Hi，我是 NoteAI 小助手 · 可拖动
        </div>
      </transition>
      <button class="ai-fab" type="button">
        <span class="pulse"></span>
        <span class="pulse delay"></span>
        <span v-if="unread" class="badge">{{ unread }}</span>
        <span class="fab-icon">✨</span>
      </button>
    </div>

    <el-drawer
      v-model="drawer"
      size="420px"
      :with-header="false"
      modal-class="ai-agent-modal"
      class="ai-agent-drawer"
      @closed="onClosed"
    >
      <div class="panel">
        <header class="panel-header">
          <div class="title-row">
            <span class="avatar">🤖</span>
            <div>
              <h3>NoteAI Copilot</h3>
              <p>你的知识副驾驶</p>
            </div>
          </div>
          <el-button :icon="Close" circle plain size="small" @click="drawer = false" />
        </header>

        <div class="messages" ref="messagesRef">
          <div v-for="(msg, idx) in messages" :key="idx" :class="['msg', msg.role]">
            <div v-if="msg.thinking" class="thinking">
              🔍 正在思考并检索知识库<span class="dots"></span>
            </div>
            <template v-else>
              <div class="bubble markdown-body" v-html="renderMd(msg.content)"></div>
              <div v-if="msg.sources?.length" class="source-list">
                <div
                  v-for="s in msg.sources"
                  :key="s.id"
                  class="source-item"
                  @click="openNote(s.id)"
                >
                  <div class="source-title">📄 {{ s.title }}</div>
                  <div class="source-meta">{{ [s.subject, s.topic].filter(Boolean).join(' / ') }}</div>
                </div>
              </div>
            </template>
          </div>
        </div>

        <div class="prompts">
          <button
            v-for="item in prompts"
            :key="item.label"
            type="button"
            class="prompt-chip"
            :disabled="busy"
            @click="runPrompt(item)"
          >
            {{ item.label }}
          </button>
        </div>

        <div class="composer">
          <el-input
            v-model="input"
            type="textarea"
            :rows="2"
            resize="none"
            placeholder="问问 NoteAI… 例如：这篇笔记的重点是什么？"
            @keydown.enter.exact.prevent="send"
          />
          <el-button type="primary" :loading="busy" @click="send">发送</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js'
import 'highlight.js/styles/atom-one-dark.css'
import { Close } from '@element-plus/icons-vue'
import { streamAgent, type AgentSourceRef, type AgentMode } from '@/api/agent'

interface ChatMessage {
  role: 'user' | 'assistant'
  content: string
  thinking?: boolean
  sources?: AgentSourceRef[]
}

interface FabPos {
  left: number
  top: number
}

const POS_KEY = 'noteai-ai-fab-pos'
const FAB_SIZE = 58
const DRAG_THRESHOLD = 6

const route = useRoute()
const router = useRouter()

const drawer = ref(false)
const hovering = ref(false)
const unread = ref(1)
const input = ref('')
const busy = ref(false)
const dragging = ref(false)
const moved = ref(false)
const pos = ref<FabPos | null>(null)
const messages = ref<ChatMessage[]>([
  {
    role: 'assistant',
    content: '你好，我是 **NoteAI Copilot**。可以帮你总结笔记、检索相似内容，或生成知识图谱思路。',
  },
])
const messagesRef = ref<HTMLElement>()
const SESSION_KEY = 'noteai-agent-session'
const sessionId = ref(localStorage.getItem(SESSION_KEY) || '')
const currentNoteId = computed(() => (route.params.id as string) || '')
let timer: ReturnType<typeof setInterval> | null = null
let thinkTimer: ReturnType<typeof setTimeout> | null = null
let dragOffsetX = 0
let dragOffsetY = 0
let activePointerId: number | null = null

const prompts: { label: string; mode: AgentMode; message: string }[] = [
  { label: '总结当前笔记', mode: 'chat', message: '总结当前笔记的要点' },
  { label: '生成复习提纲', mode: 'outline', message: '帮我整理一份复习提纲' },
  { label: '出几道练习题', mode: 'quiz', message: '帮我出几道自测练习题' },
  { label: '梳理相关关联', mode: 'chat', message: '梳理相关知识与关联内容' },
]

const agentStyle = computed(() => {
  if (!pos.value) {
    return {
      right: '28px',
      bottom: '32px',
      left: 'auto',
      top: 'auto',
    }
  }
  return {
    left: `${pos.value.left}px`,
    top: `${pos.value.top}px`,
    right: 'auto',
    bottom: 'auto',
  }
})

function clampPos(left: number, top: number): FabPos {
  const maxLeft = Math.max(8, window.innerWidth - FAB_SIZE - 8)
  const maxTop = Math.max(8, window.innerHeight - FAB_SIZE - 8)
  return {
    left: Math.min(Math.max(8, left), maxLeft),
    top: Math.min(Math.max(8, top), maxTop),
  }
}

function readStoredPos(): FabPos | null {
  try {
    const raw = localStorage.getItem(POS_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as FabPos
    if (typeof parsed.left !== 'number' || typeof parsed.top !== 'number') return null
    return clampPos(parsed.left, parsed.top)
  } catch {
    return null
  }
}

function savePos() {
  if (!pos.value) return
  localStorage.setItem(POS_KEY, JSON.stringify(pos.value))
}

function onPointerDown(e: PointerEvent) {
  if (e.button !== 0) return
  const target = e.currentTarget as HTMLElement
  const rect = target.getBoundingClientRect()

  if (!pos.value) {
    pos.value = { left: rect.left, top: rect.top }
  }

  dragging.value = true
  moved.value = false
  dragOffsetX = e.clientX - rect.left
  dragOffsetY = e.clientY - rect.top
  activePointerId = e.pointerId

  window.addEventListener('pointermove', onPointerMove)
  window.addEventListener('pointerup', onPointerUp)
  window.addEventListener('pointercancel', onPointerUp)
}

function onPointerMove(e: PointerEvent) {
  if (!dragging.value || e.pointerId !== activePointerId) return
  const next = clampPos(e.clientX - dragOffsetX, e.clientY - dragOffsetY)
  const prev = pos.value
  if (
    prev &&
    (Math.abs(next.left - prev.left) > DRAG_THRESHOLD ||
      Math.abs(next.top - prev.top) > DRAG_THRESHOLD)
  ) {
    moved.value = true
  }
  pos.value = next
}

function onPointerUp(e: PointerEvent) {
  if (e.pointerId !== activePointerId) return
  dragging.value = false
  activePointerId = null
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerup', onPointerUp)
  window.removeEventListener('pointercancel', onPointerUp)
  if (moved.value) savePos()
}

function onFabClick() {
  if (moved.value) {
    moved.value = false
    return
  }
  openDrawer()
}

function onResize() {
  if (!pos.value) return
  pos.value = clampPos(pos.value.left, pos.value.top)
  savePos()
}

onMounted(() => {
  pos.value = readStoredPos()
  window.addEventListener('resize', onResize)
  window.addEventListener('agent:ask', onAgentAsk)
})

function escapeHtml(str: string): string {
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
  highlight(str: string, lang: string): string {
    if (lang && hljs.getLanguage(lang)) {
      try {
        return `<pre class="hljs"><code>${hljs.highlight(str, { language: lang, ignoreIllegals: true }).value}</code></pre>`
      } catch {
        /* ignore */
      }
    }
    return `<pre class="hljs"><code>${escapeHtml(str)}</code></pre>`
  },
})

function renderMd(content: string) {
  return md.render(content || '')
}

function openDrawer() {
  drawer.value = true
  unread.value = 0
}

function onClosed() {
  hovering.value = false
}

async function scrollBottom() {
  await nextTick()
  if (messagesRef.value) {
    messagesRef.value.scrollTop = messagesRef.value.scrollHeight
  }
}

function clearTimers() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
  if (thinkTimer) {
    clearTimeout(thinkTimer)
    thinkTimer = null
  }
}

function openNote(noteId: string) {
  if (!noteId) return
  drawer.value = false
  router.push(`/note/${noteId}`)
}

async function ask(question: string, mode: AgentMode = 'chat', noteId?: string) {
  if (!question.trim() || busy.value) return
  busy.value = true
  messages.value.push({ role: 'user', content: question.trim() })
  messages.value.push({ role: 'assistant', content: '', thinking: true })
  await scrollBottom()

  const last = messages.value[messages.value.length - 1]
  let firstDelta = true

  await streamAgent(
    {
      message: question.trim(),
      noteId: noteId || currentNoteId.value || undefined,
      sessionId: sessionId.value || undefined,
      mode,
    },
    {
      onMeta: (meta) => {
        last.sources = meta.sources || []
        if (meta.sessionId) {
          sessionId.value = meta.sessionId
          localStorage.setItem(SESSION_KEY, meta.sessionId)
        }
      },
      onDelta: (delta) => {
        if (!delta) return
        if (firstDelta) {
          last.thinking = false
          firstDelta = false
        }
        last.content += delta
        scrollBottom()
      },
      onDone: (sid) => {
        if (sid) {
          sessionId.value = sid
          localStorage.setItem(SESSION_KEY, sid)
        }
        if (firstDelta) {
          last.thinking = false
          last.content = '（暂无回答）'
        }
        busy.value = false
      },
      onError: () => {
        last.thinking = false
        last.content = '抱歉，助手暂时连不上后端服务，请确认后端已启动后重试。'
        busy.value = false
      },
    },
  )
}

function send() {
  const q = input.value
  input.value = ''
  ask(q)
}

function runPrompt(item: { label: string; mode: AgentMode; message: string }) {
  ask(item.message, item.mode)
}

/**
 * 外部页面唤起助手：
 * - greet：仅打开抽屉，由 Copilot 发出开场白（不自动代用户提问）
 * - message：打开后立即以用户消息发起问答
 */
function onAgentAsk(ev: Event) {
  const detail = (
    ev as CustomEvent<{ message?: string; greet?: string; mode?: AgentMode; noteId?: string }>
  ).detail
  if (!detail) return
  openDrawer()
  if (detail.greet?.trim()) {
    messages.value.push({ role: 'assistant', content: detail.greet.trim() })
    scrollBottom()
    return
  }
  if (!detail.message?.trim()) return
  ask(detail.message, detail.mode || 'chat', detail.noteId)
}

onBeforeUnmount(() => {
  clearTimers()
  window.removeEventListener('resize', onResize)
  window.removeEventListener('agent:ask', onAgentAsk)
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerup', onPointerUp)
  window.removeEventListener('pointercancel', onPointerUp)
})
</script>

<style scoped lang="scss">
.ai-agent {
  position: fixed;
  z-index: 40;
  touch-action: none;
  user-select: none;

  &.dragging {
    cursor: grabbing;

    .ai-fab {
      transform: scale(1.06);
      box-shadow: 0 14px 32px rgba(22, 119, 255, 0.5);
    }
  }
}

.fab-wrap {
  position: relative;
  cursor: grab;
}

.fab-tip {
  position: absolute;
  right: 70px;
  top: 50%;
  transform: translateY(-50%);
  white-space: nowrap;
  padding: 8px 12px;
  border-radius: 10px;
  background: rgba(26, 27, 38, 0.92);
  color: #fff;
  font-size: 13px;
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.18);
}

.tip-fade-enter-active,
.tip-fade-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.tip-fade-enter-from,
.tip-fade-leave-to {
  opacity: 0;
  transform: translateY(-50%) translateX(6px);
}

.ai-fab {
  position: relative;
  width: 58px;
  height: 58px;
  border: none;
  border-radius: 50%;
  background: linear-gradient(145deg, #69b1ff, #1677ff 50%, #6d28d9);
  color: #fff;
  cursor: inherit;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 10px 28px rgba(22, 119, 255, 0.4);
  transition: transform 0.25s ease, box-shadow 0.25s ease;

  &:hover {
    transform: translateY(-2px) scale(1.04);
  }
}

.fab-icon {
  font-size: 22px;
  position: relative;
  z-index: 1;
}

.badge {
  position: absolute;
  top: 2px;
  right: 2px;
  z-index: 2;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: #f56c6c;
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  border: 2px solid #fff;
}

.pulse {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  border: 2px solid rgba(22, 119, 255, 0.45);
  animation: breath 2.2s ease-out infinite;

  &.delay {
    animation-delay: 0.8s;
  }
}

@keyframes breath {
  0% {
    transform: scale(1);
    opacity: 0.75;
  }
  100% {
    transform: scale(1.7);
    opacity: 0;
  }
}

.panel {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.82), rgba(247, 249, 252, 0.88));
  backdrop-filter: blur(16px);
  -webkit-backdrop-filter: blur(16px);
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 16px 12px;
  border-bottom: 1px solid rgba(235, 238, 245, 0.9);
}

.title-row {
  display: flex;
  gap: 10px;
  align-items: center;

  .avatar {
    width: 40px;
    height: 40px;
    border-radius: 12px;
    display: flex;
    align-items: center;
    justify-content: center;
    background: linear-gradient(135deg, #e6f4ff, #f3e8ff);
    font-size: 20px;
  }

  h3 {
    font-size: 16px;
    margin-bottom: 2px;
  }

  p {
    font-size: 12px;
    color: var(--color-text-secondary);
  }
}

.messages {
  flex: 1;
  overflow: auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.msg {
  display: flex;

  &.user {
    justify-content: flex-end;

    .bubble {
      background: linear-gradient(120deg, #1677ff, #3b82f6);
      color: #fff;
      border-radius: 14px 14px 4px 14px;

      :deep(p),
      :deep(li),
      :deep(code) {
        color: #fff;
      }

      :deep(code) {
        background: rgba(255, 255, 255, 0.18);
      }
    }
  }

  &.assistant .bubble {
    background: rgba(255, 255, 255, 0.85);
    border: 1px solid rgba(235, 238, 245, 0.95);
    border-radius: 14px 14px 14px 4px;
  }
}

.bubble {
  max-width: 92%;
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.7;
  box-shadow: 0 4px 14px rgba(149, 157, 165, 0.08);
}

.thinking {
  padding: 10px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.75);
  border: 1px dashed #c6d4f5;
  color: var(--color-text-regular);
  font-size: 13px;
}

.dots::after {
  content: '';
  animation: dots 1.2s steps(3, end) infinite;
}

@keyframes dots {
  0% {
    content: '';
  }
  33% {
    content: '.';
  }
  66% {
    content: '..';
  }
  100% {
    content: '...';
  }
}

.source-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 8px;
  max-width: 92%;
}

.source-item {
  padding: 8px 10px;
  border: 1px solid #d6e4ff;
  border-radius: 10px;
  background: #f5f9ff;
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;

  &:hover {
    transform: translateY(-1px);
    box-shadow: 0 4px 12px rgba(22, 119, 255, 0.15);
  }

  .source-title {
    font-size: 13px;
    font-weight: 600;
    color: #1d4ed8;
    line-height: 1.5;
  }

  .source-meta {
    margin-top: 2px;
    font-size: 11px;
    color: var(--color-text-secondary);
  }
}

.prompts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 0 16px 10px;
}

.prompt-chip {
  border: 1px solid #d6e4ff;
  background: #eef5ff;
  color: #1d4ed8;
  font-size: 12px;
  border-radius: 999px;
  padding: 6px 12px;
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;

  &:hover:not(:disabled) {
    transform: translateY(-1px);
    box-shadow: 0 4px 12px rgba(22, 119, 255, 0.15);
  }

  &:disabled {
    opacity: 0.55;
    cursor: not-allowed;
  }
}

.composer {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 10px;
  padding: 12px 16px 16px;
  border-top: 1px solid rgba(235, 238, 245, 0.95);
  align-items: end;
}
</style>

<style>
.ai-agent-drawer .el-drawer__body {
  padding: 0 !important;
  background: transparent !important;
}

.ai-agent-modal {
  background: rgba(15, 23, 42, 0.18) !important;
  backdrop-filter: blur(2px);
}
</style>
