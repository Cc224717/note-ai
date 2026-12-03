<template>
  <div class="page-container">
    <div class="card panel">
      <div class="panel-head">
        <div>
          <h2>内容审核</h2>
          <p class="desc">管理员专属。待审核与已处理笔记列表（真实接口）。</p>
        </div>
        <el-button @click="load">刷新</el-button>
      </div>
      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column prop="title" label="标题" min-width="220" />
        <el-table-column prop="author" label="作者" width="120" />
        <el-table-column prop="submitAt" label="提交时间" width="200" />
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" effect="light" round>
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180">
          <template #default="{ row }">
            <template v-if="row.rawStatus === 'pending'">
              <el-button link type="success" @click="approve(row as AdminReviewRow)">通过</el-button>
              <el-button link type="danger" @click="reject(row as AdminReviewRow)">驳回</el-button>
            </template>
            <span v-else class="done-tip">已处理</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchAdminReviewList,
  reviewAdminNote,
  type AdminReviewRow,
} from '@/api/admin'

const loading = ref(false)
const rows = ref<AdminReviewRow[]>([])

function statusType(status: string) {
  if (status === '已通过') return 'success'
  if (status === '已驳回') return 'danger'
  if (status === '待审核') return 'warning'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await fetchAdminReviewList()
    rows.value = res.data || []
  } finally {
    loading.value = false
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
  await reviewAdminNote(row.id, true)
  ElMessage.success(`已通过「${row.title}」`)
  await load()
}

async function reject(row: AdminReviewRow) {
  try {
    await ElMessageBox.confirm(`确认驳回「${row.title}」？`, '审核确认', {
      type: 'warning',
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await reviewAdminNote(row.id, false)
  ElMessage.warning(`已驳回「${row.title}」`)
  await load()
}

onMounted(load)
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
}

h2 {
  margin-bottom: 8px;
}

.desc {
  color: var(--color-text-secondary);
  margin-bottom: 16px;
  font-size: 14px;
}

.done-tip {
  color: var(--color-text-secondary);
  font-size: 13px;
}
</style>
