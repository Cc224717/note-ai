<template>
  <div class="graph-page">
    <div class="grid-layer"></div>

    <div class="toolbar">
      <div class="title-block">
        <h2>{{ graphMeta?.title || '知识图谱' }}</h2>
        <p>{{ graphMeta?.description || '选定笔记后，基于正文生成知识点关系图' }}</p>
      </div>

      <div class="controls">
        <el-select
          v-model="subjectFilter"
          clearable
          filterable
          placeholder="学科"
          style="width: 120px"
          @change="onSubjectChange"
        >
          <el-option v-for="s in subjects" :key="s" :label="s" :value="s" />
        </el-select>

        <el-select
          v-model="topicFilter"
          clearable
          filterable
          placeholder="细分主题"
          style="width: 140px"
          @change="onTopicChange"
        >
          <el-option v-for="t in topics" :key="t.id" :label="t.name" :value="t.id" />
        </el-select>

        <el-select
          v-model="selectedNoteId"
          filterable
          placeholder="选择笔记（生成知识点图谱）"
          style="width: 280px"
        >
          <el-option
            v-for="n in filteredNotes"
            :key="n.id"
            :label="n.title"
            :value="n.id"
          >
            <div class="note-option">
              <span class="note-title">{{ n.title }}</span>
              <span class="note-sub">{{ n.subject }} / {{ n.topic }}</span>
            </div>
          </el-option>
        </el-select>

        <el-button type="primary" :loading="loading" @click="generate('note')">
          按笔记生成
        </el-button>
        <el-button :disabled="!topicFilter" :loading="loading" @click="generate('topic')">
          按主题合并
        </el-button>
        <el-button :icon="Refresh" :loading="loading" @click="regenerate">
          重新生成
        </el-button>
      </div>
    </div>

    <div class="legend">
      <span class="lg graph">核心主题</span>
      <span class="lg section">章节要点</span>
      <span class="lg concept">知识点</span>
    </div>

    <div
      class="chart"
      v-loading="loading"
      element-loading-background="rgba(15,23,42,0.55)"
      element-loading-text="正在从笔记内容抽取知识点…"
    >
      <KgForceCanvas :data="graphData" @node-click="onNodeClick" />
    </div>

    <aside v-if="selectedNode" class="node-card">
      <header class="node-card-head">
        <div>
          <span class="kind-pill" :data-kind="selectedNode.label">{{ kindLabel(selectedNode.label) }}</span>
          <h3>{{ selectedNode.name }}</h3>
        </div>
        <button type="button" class="close-btn" title="关闭" @click="selectedNode = null">×</button>
      </header>

      <p class="node-desc">{{ selectedNode.desc || '暂无简介，可结合图谱关系与来源笔记继续了解。' }}</p>

      <div v-if="selectedRelations.length" class="rel-block">
        <h4>相邻关系</h4>
        <ul>
          <li v-for="item in selectedRelations" :key="item.key">
            <span class="rel">{{ item.relation }}</span>
            <span class="arrow">{{ item.direction === 'out' ? '→' : '←' }}</span>
            <span class="peer">{{ item.peerName }}</span>
          </li>
        </ul>
      </div>

      <div class="node-card-actions">
        <el-button type="primary" @click="askCopilotAboutNode">问 NoteAI Copilot</el-button>
        <el-button
          v-if="selectedNode.noteId || graphMeta?.noteId"
          @click="openNodeNote"
        >
          打开来源笔记
        </el-button>
      </div>
    </aside>

    <div v-if="graphMeta?.noteTitle" class="source-chip">
      来源笔记：{{ graphMeta.noteTitle }}
      <el-button v-if="graphMeta.noteId" link type="primary" @click="goNote">打开</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import {
  fetchGraphData,
  fetchGraphNoteOptions,
  regenerateGraphData,
  type GraphData,
  type GraphMeta,
  type GraphNode,
  type GraphNodeLabel,
  type GraphNoteOption,
} from '@/api/graph'
import KgForceCanvas from './KgForceCanvas.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const noteOptions = ref<GraphNoteOption[]>([])
const selectedNoteId = ref('')
const subjectFilter = ref('')
const topicFilter = ref('')
const graphData = ref<GraphData | null>(null)
const selectedNode = ref<GraphNode | null>(null)
const graphMeta = computed<GraphMeta | null>(() => graphData.value?.meta ?? null)

const RELATION_EN: Record<string, string> = {
  contains: 'contains',
  related_to: 'related_to',
  related: 'related_to',
  precedes: 'precedes',
  contrasts_with: 'contrasts_with',
  derived_from: 'derived_from',
  包含: 'contains',
  关联: 'related_to',
  前置: 'precedes',
  对比: 'contrasts_with',
  推导: 'derived_from',
}

type NodeRelationItem = {
  key: string
  relation: string
  peerName: string
  direction: 'out' | 'in'
}

const selectedRelations = computed<NodeRelationItem[]>(() => {
  const node = selectedNode.value
  const data = graphData.value
  if (!node || !data) return []
  const byId = new Map(data.nodes.map((n) => [n.id, n]))
  const items: NodeRelationItem[] = []
  for (const link of data.links) {
    const rel = RELATION_EN[link.relation] || link.relation || 'related_to'
    if (link.source === node.id) {
      const peer = byId.get(link.target)
      if (!peer) continue
      items.push({
        key: `${link.id}-out`,
        relation: rel,
        peerName: peer.name,
        direction: 'out',
      })
    } else if (link.target === node.id) {
      const peer = byId.get(link.source)
      if (!peer) continue
      items.push({
        key: `${link.id}-in`,
        relation: rel,
        peerName: peer.name,
        direction: 'in',
      })
    }
  }
  return items.slice(0, 12)
})

function kindLabel(label: GraphNodeLabel) {
  if (label === 'Graph') return '核心主题'
  if (label === 'Section') return '章节要点'
  return '知识点'
}

/** Copilot 开场：给可选方向，比「你想了解哪些内容」更好引导 */
function buildCopilotGreeting(name: string) {
  return `关于「${name}」，我可以帮你：讲清定义与要点、梳理它和其他知识点的关系，或结合笔记举个例子。你想先从哪一块开始？`
}

const subjects = computed(() =>
  [...new Set(noteOptions.value.map((n) => n.subject).filter(Boolean))].sort(),
)

const topics = computed(() => {
  const map = new Map<string, { id: string; name: string }>()
  for (const n of noteOptions.value) {
    if (subjectFilter.value && n.subject !== subjectFilter.value) continue
    if (n.topicId && n.topic) map.set(n.topicId, { id: n.topicId, name: n.topic })
  }
  return [...map.values()].sort((a, b) => a.name.localeCompare(b.name, 'zh'))
})

const filteredNotes = computed(() => {
  return noteOptions.value.filter((n) => {
    if (subjectFilter.value && n.subject !== subjectFilter.value) return false
    if (topicFilter.value && n.topicId !== topicFilter.value) return false
    return true
  })
})

function onNodeClick(node: GraphNode) {
  selectedNode.value = node
}

function askCopilotAboutNode() {
  const node = selectedNode.value
  if (!node) return
  window.dispatchEvent(
    new CustomEvent('agent:ask', {
      detail: {
        greet: buildCopilotGreeting(node.name),
        noteId: node.noteId || graphMeta.value?.noteId || undefined,
      },
    }),
  )
}

function openNodeNote() {
  const id = selectedNode.value?.noteId || graphMeta.value?.noteId
  if (!id) return
  router.push(`/note/${id}`)
}

async function loadOptions() {
  const res = await fetchGraphNoteOptions()
  noteOptions.value = res.data || []
}

function pickDefaultNote() {
  const qNote = String(route.query.noteId || '')
  if (qNote && noteOptions.value.some((n) => n.id === qNote)) {
    selectedNoteId.value = qNote
    const hit = noteOptions.value.find((n) => n.id === qNote)
    if (hit) {
      subjectFilter.value = hit.subject
      topicFilter.value = hit.topicId
    }
    return
  }
  const ds = noteOptions.value.find(
    (n) => n.topic?.includes('数据结构') || n.title.includes('数据结构') || n.title.includes('链表'),
  )
  const first = ds || filteredNotes.value[0] || noteOptions.value[0]
  if (first) {
    selectedNoteId.value = first.id
    subjectFilter.value = first.subject
    topicFilter.value = first.topicId
  }
}

async function generate(mode: 'note' | 'topic') {
  loading.value = true
  try {
    if (mode === 'topic') {
      if (!topicFilter.value) {
        ElMessage.warning('请先选择细分主题')
        return
      }
      const res = await fetchGraphData({ topicId: topicFilter.value })
      graphData.value = res.data
      ElMessage.success('已按主题合并生成知识点图谱')
      return
    }

    if (!selectedNoteId.value) {
      ElMessage.warning('请先选择一篇笔记')
      return
    }
    const res = await fetchGraphData({ noteId: selectedNoteId.value })
    graphData.value = res.data
    router.replace({ query: { ...route.query, noteId: selectedNoteId.value } })
  } finally {
    loading.value = false
  }
}

async function regenerate() {
  loading.value = true
  try {
    if (selectedNoteId.value) {
      const res = await regenerateGraphData({ noteId: selectedNoteId.value })
      graphData.value = res.data
      ElMessage.success('图谱已按当前笔记重新生成')
      return
    }
    if (topicFilter.value) {
      const res = await regenerateGraphData({ topicId: topicFilter.value })
      graphData.value = res.data
      ElMessage.success('图谱已按当前主题重新生成')
      return
    }
    ElMessage.warning('请先选择笔记或主题')
  } finally {
    loading.value = false
  }
}

function onSubjectChange() {
  topicFilter.value = ''
  const still = filteredNotes.value.find((n) => n.id === selectedNoteId.value)
  if (!still) selectedNoteId.value = filteredNotes.value[0]?.id || ''
}

function onTopicChange() {
  const still = filteredNotes.value.find((n) => n.id === selectedNoteId.value)
  if (!still) selectedNoteId.value = filteredNotes.value[0]?.id || ''
}

function goNote() {
  if (!graphMeta.value?.noteId) return
  router.push(`/note/${graphMeta.value.noteId}`)
}

watch(selectedNoteId, (id) => {
  const hit = noteOptions.value.find((n) => n.id === id)
  if (!hit) return
  if (!subjectFilter.value) subjectFilter.value = hit.subject
  if (!topicFilter.value) topicFilter.value = hit.topicId
})

watch(graphData, () => {
  selectedNode.value = null
})

onMounted(async () => {
  loading.value = true
  try {
    await loadOptions()
    pickDefaultNote()
    if (selectedNoteId.value) {
      const res = await fetchGraphData({ noteId: selectedNoteId.value })
      graphData.value = res.data
    } else {
      const res = await fetchGraphData()
      graphData.value = res.data
    }
  } finally {
    loading.value = false
  }
})
</script>

<style scoped lang="scss">
.graph-page {
  height: calc(100vh - 60px);
  background: #0f172a;
  position: relative;
  overflow: hidden;
}

.grid-layer {
  position: absolute;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  background-image:
    radial-gradient(rgba(148, 163, 184, 0.16) 1px, transparent 1px),
    linear-gradient(rgba(56, 189, 248, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(56, 189, 248, 0.04) 1px, transparent 1px);
  background-size:
    28px 28px,
    56px 56px,
    56px 56px;
  mask-image: radial-gradient(circle at center, #000 35%, transparent 90%);
}

.toolbar {
  position: absolute;
  top: 16px;
  right: 20px;
  left: 20px;
  z-index: 2;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  pointer-events: none;

  .controls {
    pointer-events: auto;
  }

  .title-block {
    pointer-events: none;
  }
}

.title-block {
  color: #fff;
  max-width: 420px;

  h2 {
    font-size: 22px;
    letter-spacing: 0.04em;
    margin-bottom: 4px;
  }

  p {
    font-size: 13px;
    color: rgba(226, 232, 240, 0.55);
    line-height: 1.5;
  }
}

.controls {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

.note-option {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
  padding: 2px 0;

  .note-title {
    color: var(--el-text-color-primary);
  }

  .note-sub {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.legend {
  position: absolute;
  top: 108px;
  left: 20px;
  z-index: 2;
  display: flex;
  gap: 12px;
  pointer-events: none;

  .lg {
    color: rgba(226, 232, 240, 0.85);
    font-size: 12px;
    display: inline-flex;
    align-items: center;
    gap: 6px;

    &::before {
      content: '';
      width: 10px;
      height: 10px;
      border-radius: 50%;
      box-shadow: 0 0 10px currentColor;
    }

    &.graph::before {
      background: #38bdf8;
      color: #38bdf8;
    }
    &.section::before {
      background: #a78bfa;
      color: #a78bfa;
    }
    &.concept::before {
      background: #34d399;
      color: #34d399;
    }
  }
}

.chart {
  position: relative;
  z-index: 1;
  width: 100%;
  height: 100%;
}

.source-chip {
  position: absolute;
  left: 20px;
  bottom: 18px;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.78);
  border: 1px solid rgba(56, 189, 248, 0.28);
  color: rgba(226, 232, 240, 0.88);
  font-size: 12px;
  backdrop-filter: blur(8px);
}

.node-card {
  position: absolute;
  top: 150px;
  right: 20px;
  z-index: 4;
  width: min(360px, calc(100vw - 40px));
  max-height: calc(100% - 190px);
  overflow: auto;
  padding: 16px;
  border-radius: 16px;
  background: rgba(15, 23, 42, 0.92);
  border: 1px solid rgba(56, 189, 248, 0.28);
  box-shadow: 0 16px 40px rgba(2, 8, 23, 0.45);
  backdrop-filter: blur(12px);
  color: #e2e8f0;
}

.node-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;

  h3 {
    margin: 8px 0 0;
    font-size: 18px;
    line-height: 1.35;
    color: #f8fafc;
  }
}

.kind-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  background: rgba(52, 211, 153, 0.16);
  color: #6ee7b7;
  border: 1px solid rgba(52, 211, 153, 0.35);

  &[data-kind='Graph'] {
    background: rgba(56, 189, 248, 0.16);
    color: #7dd3fc;
    border-color: rgba(56, 189, 248, 0.35);
  }

  &[data-kind='Section'] {
    background: rgba(167, 139, 250, 0.16);
    color: #c4b5fd;
    border-color: rgba(167, 139, 250, 0.35);
  }
}

.close-btn {
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  background: rgba(148, 163, 184, 0.12);
  color: #cbd5e1;
  font-size: 18px;
  line-height: 1;
  cursor: pointer;

  &:hover {
    background: rgba(148, 163, 184, 0.22);
    color: #fff;
  }
}

.node-desc {
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: rgba(226, 232, 240, 0.78);
}

.rel-block {
  margin-bottom: 14px;

  h4 {
    margin: 0 0 8px;
    font-size: 12px;
    color: #94a3b8;
    font-weight: 600;
  }

  ul {
    list-style: none;
    margin: 0;
    padding: 0;
    display: flex;
    flex-direction: column;
    gap: 6px;
  }

  li {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: #cbd5e1;
  }

  .rel {
    padding: 1px 6px;
    border-radius: 6px;
    background: rgba(56, 189, 248, 0.12);
    color: #7dd3fc;
    font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  }

  .arrow {
    color: #64748b;
  }

  .peer {
    color: #e2e8f0;
  }
}

.node-card-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
