<template>
  <div class="page-container">
    <div class="card panel">
      <div class="panel-head">
        <div>
          <h2>内容审核</h2>
          <p class="desc">预览正文、按状态筛选；驳回须填写理由；已发布笔记可下架。</p>
        </div>
        <div class="head-actions">
          <el-select
            v-model="statusFilter"
            clearable
            placeholder="状态"
            style="width: 140px"
            @change="onFilterChange"
          >
            <el-option label="待审核" value="pending" />
            <el-option label="已通过" value="published" />
            <el-option label="已驳回" value="rejected" />
            <el-option label="已下架" value="offline" />
          </el-select>
          <el-input
            v-model="keyword"
            clearable
            placeholder="标题 / 作者"
            style="width: 200px"
            @clear="onFilterChange"
            @keyup.enter="onFilterChange"
          />
          <el-button type="primary" @click="onFilterChange">查询</el-button>
          <el-button @click="load">刷新</el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
        <el-table-column prop="author" label="作者" width="110" />
        <el-table-column label="分类" width="160" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.topic ? `${row.subject} / ${row.topic}` : row.subject || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="submitAt" label="提交时间" width="190" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" effect="light" round>
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="理由" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.rejectReason" class="reason-text">{{ row.rejectReason }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="preview(row as AdminReviewRow)">预览</el-button>
            <template v-if="row.rawStatus === 'pending'">
              <el-button link type="success" @click="approve(row as AdminReviewRow)">通过</el-button>
              <el-button link type="danger" @click="reject(row as AdminReviewRow)">驳回</el-button>
            </template>
            <template v-else-if="row.rawStatus === 'published'">
              <el-button link type="warning" @click="takeDown(row as AdminReviewRow)">下架</el-button>
            </template>
            <span v-else class="done-tip">已处理</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          background
          layout="total, sizes, prev, pager, next"
          :total="total"
          :page-sizes="[10, 20, 50]"
          @current-change="load"
          @size-change="onSizeChange"
        />
      </div>
    </div>

    <el-drawer
      v-model="drawerVisible"
      direction="rtl"
      size="46%"
      :with-header="false"
      destroy-on-close
    >
      <div class="drawer-panel" v-loading="previewLoading">
        <div class="drawer-top">
          <div>
            <h3>审核预览</h3>
            <p v-if="previewNote" class="drawer-sub">
              {{ previewNote.statusLabel || previewNote.status }}
              · {{ previewNote.author?.name }}
            </p>
          </div>
          <el-button circle plain @click="drawerVisible = false">×</el-button>
        </div>

        <template v-if="previewNote">
          <h2 class="drawer-title">{{ previewNote.title }}</h2>
          <div class="tags">
            <span class="capsule-tag">
              {{
                previewNote.topic
                  ? `${previewNote.subject} / ${previewNote.topic}`
                  : previewNote.subject
              }}
            </span>
            <span v-for="tag in previewNote.tags || []" :key="tag" class="capsule-tag">{{
              tag
            }}</span>
          </div>
          <el-alert
            v-if="previewNote.rejectReason"
            :title="`处理理由：${previewNote.rejectReason}`"
            type="warning"
            :closable="false"
            show-icon
            class="reason-alert"
          />
          <p class="drawer-summary">{{ previewNote.summary }}</p>
          <div class="markdown-body drawer-md" v-html="previewHtml"></div>

          <div class="drawer-actions" v-if="activeRow">
            <template v-if="activeRow.rawStatus === 'pending'">
              <el-button type="success" @click="approve(activeRow)">通过</el-button>
              <el-button type="danger" @click="reject(activeRow)">驳回</el-button>
            </template>
            <el-button
              v-else-if="activeRow.rawStatus === 'published'"
              type="warning"
              @click="takeDown(activeRow)"
            >
              下架
            </el-button>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import MarkdownIt from 'markdown-it'
import {
  fetchAdminNoteDetail,
  fetchAdminReviewList,
  reviewAdminNote,
  takeDownAdminNote,
  type AdminNoteDetail,
  type AdminReviewRow,
} from '@/api/admin'

const route = useRoute()
const md = new MarkdownIt({ html: false, linkify: true, breaks: true })

const loading = ref(false)
const rows = ref<AdminReviewRow[]>([])
const statusFilter = ref('')
const keyword = ref('')
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)

const drawerVisible = ref(false)
const previewLoading = ref(false)
const previewNote = ref<AdminNoteDetail | null>(null)
const previewHtml = ref('')
const activeRow = ref<AdminReviewRow | null>(null)

function statusType(status: string) {
  if (status === '已通过') return 'success'
  if (status === '已驳回') return 'danger'
  if (status === '待审核') return 'warning'
  if (status === '已下架') return 'info'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await fetchAdminReviewList({
      page: page.value,
      pageSize: pageSize.value,
      status: statusFilter.value || undefined,
      keyword: keyword.value.trim() || undefined,
    })
    rows.value = res.data?.list || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

function onFilterChange() {
  page.value = 1
  load()
}

function onSizeChange() {
  page.value = 1
  load()
}

async function preview(row: AdminReviewRow) {
  activeRow.value = row
  drawerVisible.value = true
  previewLoading.value = true
  previewNote.value = null
  previewHtml.value = ''
  try {
    const res = await fetchAdminNoteDetail(row.id)
    previewNote.value = res.data
    previewHtml.value = md.render(res.data?.content || '')
  } catch {
    drawerVisible.value = false
  } finally {
    previewLoading.value = false
  }
}

async function approve(row: AdminReviewRow) {
  try {
    await ElMessageBox.confirm(`确认通过「${row.title}」？`, '审核确认', {
      type: 'success',
      confirmButtonText: '通过',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await reviewAdminNote(row.id, true)
    ElMessage.success(`已通过「${row.title}」`)
    drawerVisible.value = false
    await load()
  } catch {
    // 错误由拦截器提示
  }
}

async function reject(row: AdminReviewRow) {
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      `请填写驳回「${row.title}」的理由（学生可见）`,
      '审核驳回',
      {
        type: 'warning',
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：内容不完整 / 存在不当表述',
        inputValidator: (v) => {
          if (!v || !String(v).trim()) return '请填写驳回理由'
          if (String(v).trim().length > 500) return '理由不超过 500 字'
          return true
        },
      },
    )
    reason = String(value).trim()
  } catch {
    return
  }
  try {
    await reviewAdminNote(row.id, false, reason)
    ElMessage.warning(`已驳回「${row.title}」`)
    drawerVisible.value = false
    await load()
  } catch {
    // 错误由拦截器提示
  }
}

async function takeDown(row: AdminReviewRow) {
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      `确认下架「${row.title}」？下架后将从广场隐藏，理由对学生可见。`,
      '内容下架',
      {
        type: 'warning',
        confirmButtonText: '确认下架',
        cancelButtonText: '取消',
        inputPlaceholder: '下架理由（可留空，将使用默认文案）',
        inputValue: '',
      },
    )
    reason = String(value || '').trim()
  } catch {
    return
  }
  try {
    await takeDownAdminNote(row.id, reason || undefined)
    ElMessage.success(`已下架「${row.title}」`)
    drawerVisible.value = false
    await load()
  } catch {
    // 错误由拦截器提示
  }
}

function applyAuthorQuery() {
  const author = String(route.query.author || '').trim()
  if (author) {
    keyword.value = author
    statusFilter.value = ''
    page.value = 1
  }
}

onMounted(async () => {
  applyAuthorQuery()
  await load()
})

watch(
  () => route.query.author,
  async () => {
    applyAuthorQuery()
    await load()
  },
)
</script>

<style scoped lang="scss">
.panel {
  padding: 20px 24px;
}

.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 8px;
}

.head-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

h2 {
  margin-bottom: 8px;
}

.desc {
  color: var(--color-text-secondary);
  margin-bottom: 16px;
  font-size: 14px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.done-tip {
  color: var(--color-text-secondary);
  font-size: 13px;
  margin-left: 4px;
}

.reason-text {
  color: #d48806;
  font-size: 13px;
}

.muted {
  color: var(--color-text-secondary);
}

.drawer-panel {
  padding: 8px 4px 24px;
}

.drawer-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}

.drawer-sub {
  margin-top: 4px;
  color: var(--color-text-secondary);
  font-size: 13px;
}

.drawer-title {
  font-size: 22px;
  margin-bottom: 12px;
  line-height: 1.35;
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.capsule-tag {
  display: inline-flex;
  align-items: center;
  padding: 2px 10px;
  border-radius: 999px;
  background: #eef5ff;
  color: #1677ff;
  font-size: 12px;
}

.reason-alert {
  margin-bottom: 12px;
}

.drawer-summary {
  color: var(--color-text-secondary);
  margin-bottom: 16px;
  line-height: 1.6;
}

.drawer-md {
  font-size: 14px;
  line-height: 1.75;
}

.drawer-actions {
  margin-top: 20px;
  display: flex;
  gap: 10px;
}
</style>
