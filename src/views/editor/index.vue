<template>
  <div class="editor-page page-container">
    <div class="top-bar card">
      <el-input
        v-model="form.title"
        class="title-input"
        placeholder="请输入笔记标题"
        maxlength="80"
        show-word-limit
      />
      <el-select
        v-model="form.subjectId"
        class="category-select"
        placeholder="学科"
        filterable
        style="width: 140px"
        @change="onSubjectChange"
      >
        <el-option v-for="s in subjects" :key="s.id" :label="s.name" :value="s.id">
          <span class="opt-color" :style="{ background: s.color }" />
          <span>{{ s.name }}</span>
        </el-option>
      </el-select>
      <el-select
        v-model="form.topic"
        class="category-select"
        placeholder="细分主题"
        filterable
        allow-create
        default-first-option
        style="width: 160px"
        :disabled="!form.subjectId"
        @change="onTopicChange"
      >
        <el-option v-for="t in currentTopics" :key="t.id" :label="t.name" :value="t.name" />
      </el-select>
      <el-button plain :icon="FolderAdd" title="管理分类" @click="router.push('/categories')">
        分类
      </el-button>
      <el-select
        v-model="form.tags"
        multiple
        filterable
        allow-create
        default-first-option
        collapse-tags
        collapse-tags-tooltip
        placeholder="标签"
        style="width: 220px"
      >
        <el-option v-for="t in tagOptions" :key="t" :label="t" :value="t" />
      </el-select>
      <div class="visibility">
        <span>{{ form.isPublic ? '公开' : '私密' }}</span>
        <el-switch v-model="form.isPublic" inline-prompt active-text="公" inactive-text="私" />
      </div>
      <div class="ai-actions">
        <el-button type="warning" plain :icon="MagicStick" :loading="summarizing" @click="aiSummary">
          AI 一键总结
        </el-button>
        <el-button type="success" plain :icon="Share" @click="goGraph">生成知识图谱</el-button>
      </div>
    </div>

    <div class="editor-body card">
      <div class="pane left">
        <div class="pane-title">Markdown 编辑</div>
        <div id="vditor" class="vditor-host"></div>
      </div>
      <div class="pane right">
        <div class="pane-title">实时预览</div>
        <div class="markdown-body preview" v-html="previewHtml"></div>
      </div>
    </div>

    <div class="footer-bar card">
      <el-upload
        :show-file-list="false"
        :http-request="onUploadCover"
        accept="image/*"
      >
        <el-button plain :loading="uploading">上传封面(OSS)</el-button>
      </el-upload>
      <span v-if="form.cover" class="cover-tip">已设置封面</span>
      <el-button :loading="savingDraft" @click="save('draft')">保存草稿</el-button>
      <el-button type="primary" :loading="publishing" @click="save('published')">提交发布(待审)</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import Vditor from 'vditor'
import 'vditor/dist/index.css'
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js'
import 'highlight.js/styles/atom-one-dark.css'
import { FolderAdd, MagicStick, Share } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ensureTopicApi,
  fetchCategoryList,
  getSubjects,
  getTopicsBySubject,
  type NoteCategory,
} from '@/api/category'
import { saveNoteApi } from '@/api/note'
import { uploadFile } from '@/api/upload'
import request, { type ApiResponse } from '@/utils/request'

const router = useRouter()
let vditor: Vditor | null = null

const categoryList = ref<NoteCategory[]>([])
const subjects = computed(() => getSubjects(categoryList.value))
const currentTopics = computed(() =>
  form.subjectId ? getTopicsBySubject(categoryList.value, form.subjectId) : [],
)

const tagOptions = [
  '链表',
  '矩阵',
  '力学',
  '词汇',
  '供需',
  '需求',
  '近代史',
  'UI',
  '复盘',
  'TCP',
]

const form = reactive({
  title: '',
  subjectId: '',
  topic: '',
  tags: ['链表'] as string[],
  isPublic: true,
  cover: '',
  content: `# 跨学科知识笔记\n\n## 今日主题\n\n记录一个知识点：定义、例题与个人理解。\n\n## 要点\n\n- 属于哪个学科？\n- 细分主题是什么？\n- 如何用自己的话讲清楚？\n`,
})
const uploading = ref(false)

async function loadCategories() {
  const res = await fetchCategoryList()
  categoryList.value = res.data
  const first = subjects.value[0]
  if (!form.subjectId && first) {
    form.subjectId = first.id
  }
  const topics = getTopicsBySubject(categoryList.value, form.subjectId)
  if (!form.topic || !topics.some((t) => t.name === form.topic)) {
    form.topic = topics[0]?.name || ''
  }
}

function onSubjectChange() {
  const topics = getTopicsBySubject(categoryList.value, form.subjectId)
  form.topic = topics[0]?.name || ''
}

async function onTopicChange(value: string) {
  const name = String(value || '').trim()
  if (!name || !form.subjectId) return
  if (currentTopics.value.some((t) => t.name === name)) return
  try {
    const res = await ensureTopicApi(form.subjectId, name)
    categoryList.value = [...categoryList.value, res.data]
    form.topic = res.data.name
    ElMessage.success(`已在当前学科下新建细分「${res.data.name}」`)
  } catch (e) {
    ElMessage.error((e as Error).message || '创建细分失败')
    form.topic = currentTopics.value[0]?.name || ''
  }
}

const previewHtml = ref('')
const summarizing = ref(false)
const savingDraft = ref(false)
const publishing = ref(false)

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

function renderPreview(value: string) {
  form.content = value
  previewHtml.value = md.render(value || '')
}

onMounted(async () => {
  await loadCategories()
  await nextTick()
  vditor = new Vditor('vditor', {
    height: '100%',
    mode: 'ir',
    placeholder: '开始书写你的知识笔记…',
    toolbarConfig: { pin: true },
    cache: { enable: false },
    preview: { delay: 200 },
    value: form.content,
    input: renderPreview,
    after: () => {
      renderPreview(form.content)
    },
  })
})

onBeforeUnmount(() => {
  vditor?.destroy()
  vditor = null
})

async function aiSummary() {
  summarizing.value = true
  try {
    const subjectName = subjects.value.find((s) => s.id === form.subjectId)?.name || ''
    const content = vditor?.getValue() || form.content
    const res = await request.post<any, { data: ApiResponse<any> }>('/notes/ai-structure', {
      title: form.title || '未命名笔记',
      subject: subjectName,
      topic: form.topic,
      content,
    })
    const data = res.data.data || {}
    const tags = Array.isArray(data.tags) ? data.tags.join('、') : ''
    const points = Array.isArray(data.keyPoints) ? data.keyPoints.map((x: string) => `• ${x}`).join('\n') : ''
    const text = `${data.summary || ''}\n\n推荐标签：${tags}\n\n知识要点：\n${points}\n\n来源：${data.source || 'spring-ai'}`
    if (Array.isArray(data.tags) && data.tags.length) {
      form.tags = Array.from(new Set([...form.tags, ...data.tags])).slice(0, 8)
    }
    await ElMessageBox.alert(text, 'AI 结构化总结（非闲聊）', {
      confirmButtonText: '知道了',
      customClass: 'ai-summary-box',
    })
  } finally {
    summarizing.value = false
  }
}

async function onUploadCover(option: any) {
  uploading.value = true
  try {
    const res = await uploadFile(option.file as File, 'cover')
    form.cover = res.data.url
    ElMessage.success('封面上传成功')
    option.onSuccess?.(res)
  } catch (e) {
    option.onError?.(e)
  } finally {
    uploading.value = false
  }
}

function goGraph() {
  ElMessage.success('正在根据笔记内容生成知识图谱…')
  router.push('/graph')
}

async function save(status: 'draft' | 'published') {
  if (!form.title.trim()) {
    ElMessage.warning('请先填写标题')
    return
  }
  const subjectName = subjects.value.find((s) => s.id === form.subjectId)?.name
  if (!subjectName) {
    ElMessage.warning('请选择学科')
    return
  }
  if (!form.topic.trim()) {
    ElMessage.warning('请选择或新建细分主题')
    return
  }
  const content = vditor?.getValue() || form.content
  if (status === 'draft') savingDraft.value = true
  else publishing.value = true
  try {
    await saveNoteApi({
      title: form.title,
      subject: subjectName,
      topic: form.topic,
      tags: form.tags,
      isPublic: form.isPublic,
      content,
      status,
      cover: form.cover || undefined,
    })
    ElMessage.success(status === 'draft' ? '草稿已保存' : '已提交，等待管理员审核')
  } finally {
    savingDraft.value = false
    publishing.value = false
  }
}
</script>

<style scoped lang="scss">
.cover-tip {
  font-size: 13px;
  color: var(--color-text-secondary, #64748b);
}

.editor-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
  height: calc(100vh - 60px);
  max-width: 1400px;
  margin: 0 auto;
}

.top-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;

  .title-input {
    flex: 1;
    min-width: 220px;
  }

  .visibility {
    display: flex;
    align-items: center;
    gap: 8px;
    color: $text-regular;
    font-size: 14px;
  }

  .ai-actions {
    margin-left: auto;
    display: flex;
    gap: 8px;
  }
}

.opt-color {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 8px;
  vertical-align: middle;
}

.editor-body {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 1fr 1fr;
  overflow: hidden;
}

.pane {
  min-height: 0;
  display: flex;
  flex-direction: column;
  border-right: 1px solid $border-color;

  &:last-child {
    border-right: none;
  }
}

.pane-title {
  padding: 10px 16px;
  font-size: 13px;
  font-weight: 600;
  color: $text-secondary;
  border-bottom: 1px solid $border-color;
  background: #fafbfd;
}

.vditor-host {
  flex: 1;
  min-height: 0;

  :deep(.vditor) {
    border: none;
    border-radius: 0;
  }
}

.preview {
  flex: 1;
  overflow: auto;
  padding: 16px 20px;
  background: #fff;
}

.footer-bar {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  padding: 12px 16px;
}

@media (max-width: 960px) {
  .editor-body {
    grid-template-columns: 1fr;
  }
}
</style>
