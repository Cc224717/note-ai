<template>
  <div class="page-container">
    <div class="card panel">
      <div class="panel-head">
        <div>
          <h2>用户管理</h2>
          <p class="desc">管理员专属。查看、筛选与禁用平台用户（真实接口）。</p>
        </div>
        <el-button @click="load">刷新</el-button>
      </div>

      <div class="toolbar">
        <el-input
          v-model="keyword"
          clearable
          placeholder="搜索昵称 / 账号 / ID"
          style="width: 240px"
          @clear="onFilterChange"
          @keyup.enter="onFilterChange"
        />
        <el-select
          v-model="roleFilter"
          clearable
          placeholder="角色"
          style="width: 120px"
          @change="onFilterChange"
        >
          <el-option label="学生" value="student" />
          <el-option label="管理员" value="admin" />
        </el-select>
        <el-select
          v-model="statusFilter"
          clearable
          placeholder="状态"
          style="width: 120px"
          @change="onFilterChange"
        >
          <el-option label="正常" value="normal" />
          <el-option label="已禁用" value="disabled" />
        </el-select>
        <el-button type="primary" @click="onFilterChange">查询</el-button>
      </div>

      <el-table v-loading="loading" :data="users" stripe>
        <el-table-column prop="id" label="ID" width="110" />
        <el-table-column label="用户" min-width="180">
          <template #default="{ row }">
            <div class="user-cell">
              <el-avatar :size="32" :src="row.avatar">{{ row.nickname?.slice(0, 1) }}</el-avatar>
              <div>
                <div class="name">{{ row.nickname }}</div>
                <div class="email">@{{ row.username }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="110">
          <template #default="{ row }">
            <el-tag :type="row.role === 'admin' ? 'danger' : 'primary'" effect="light" round>
              {{ row.role === 'admin' ? '管理员' : '学生' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="笔记数" width="90">
          <template #default="{ row }">
            <el-button
              v-if="row.role !== 'admin' && row.noteCount > 0"
              link
              type="primary"
              @click="viewNotes(row as AdminUserRow)"
            >
              {{ row.noteCount }}
            </el-button>
            <span v-else>{{ row.noteCount }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="注册时间" min-width="160" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'normal' ? 'success' : 'info'" effect="light" round>
              {{ row.status === 'normal' ? '正常' : '已禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <template v-if="row.role !== 'admin'">
              <el-button
                v-if="row.noteCount > 0"
                link
                type="primary"
                @click="viewNotes(row as AdminUserRow)"
              >
                看笔记
              </el-button>
              <el-button
                link
                :type="row.status === 'normal' ? 'warning' : 'success'"
                @click="toggleStatus(row as AdminUserRow)"
              >
                {{ row.status === 'normal' ? '禁用' : '启用' }}
              </el-button>
              <el-button link type="primary" @click="resetPwd(row as AdminUserRow)">重置密码</el-button>
            </template>
            <span v-else class="done-tip">系统账号</span>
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
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchAdminUsers,
  resetAdminUserPassword,
  updateAdminUserStatus,
  type AdminUserRow,
} from '@/api/admin'

const router = useRouter()

const keyword = ref('')
const roleFilter = ref('')
const statusFilter = ref('')
const loading = ref(false)
const users = ref<AdminUserRow[]>([])
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)

async function load() {
  loading.value = true
  try {
    const res = await fetchAdminUsers({
      page: page.value,
      pageSize: pageSize.value,
      keyword: keyword.value.trim() || undefined,
      role: roleFilter.value || undefined,
      status: statusFilter.value || undefined,
    })
    users.value = res.data?.list || []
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

/** 跳转内容审核，按作者昵称筛选该用户全部笔记 */
function viewNotes(row: AdminUserRow) {
  router.push({ path: '/admin/review', query: { author: row.nickname } })
}

async function toggleStatus(row: AdminUserRow) {
  const next = row.status === 'normal' ? 'disabled' : 'normal'
  const action = next === 'disabled' ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(`确认${action}用户「${row.nickname}」？`, '操作确认', {
      type: 'warning',
      confirmButtonText: '确认',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await updateAdminUserStatus(row.id, next)
  row.status = next
  ElMessage.success(`已将「${row.nickname}」设为${next === 'normal' ? '正常' : '已禁用'}`)
}

async function resetPwd(row: AdminUserRow) {
  try {
    await ElMessageBox.confirm(
      `确认将「${row.nickname}」的密码重置为 123456？`,
      '重置密码',
      { type: 'warning', confirmButtonText: '确认重置', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  await resetAdminUserPassword(row.id)
  ElMessage.success(`已重置「${row.nickname}」的密码为 123456`)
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
  margin-bottom: 4px;
}

h2 {
  margin-bottom: 8px;
}

.desc {
  color: var(--color-text-secondary);
  margin-bottom: 16px;
  font-size: 14px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;

  .name {
    font-weight: 600;
    line-height: 1.2;
  }

  .email {
    margin-top: 2px;
    font-size: 12px;
    color: var(--color-text-secondary);
  }
}

.done-tip {
  color: var(--color-text-secondary);
  font-size: 13px;
}
</style>
