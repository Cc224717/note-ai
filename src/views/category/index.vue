<template>
  <div class="page-container category-page">
    <div class="card panel">
      <div class="panel-head">
        <div>
          <h2>笔记分类</h2>
          <p class="desc">先建学科，再在学科下添加细分主题。写笔记与广场筛选都按这两级使用。</p>
        </div>
        <div class="head-actions">
          <el-button @click="openCreateSubject">新建学科</el-button>
          <el-button type="primary" :icon="Plus" @click="openCreateTopic()">新建细分</el-button>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="tree"
        row-key="id"
        :default-expand-all="false"
        stripe
        empty-text="暂无学科分类"
      >
        <el-table-column label="名称" min-width="200">
          <template #default="{ row }">
            <span class="name-cell">
              <span class="color-dot" :style="{ background: row.color }" />
              <span class="level-tag" :class="row.parentId ? 'topic' : 'subject'">
                {{ row.parentId ? '细分' : '学科' }}
              </span>
              {{ row.name }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="描述" min-width="220" show-overflow-tooltip />
        <el-table-column prop="noteCount" label="笔记数" width="90" align="center" />
        <el-table-column label="创建时间" width="130">
          <template #default="{ row }">
            {{ formatDate(row.createdAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="scope">
            <el-button
              v-if="!scope.row.parentId"
              link
              type="primary"
              @click="openCreateTopic(scope.row.id)"
            >
              加细分
            </el-button>
            <el-button link type="primary" @click="openEdit(scope.row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogTitle"
      width="460px"
      destroy-on-close
      @closed="resetForm"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="84px">
        <el-form-item v-if="formMode !== 'edit' && form.parentId !== null" label="所属学科" prop="parentId">
          <el-select v-model="form.parentId" placeholder="选择学科" style="width: 100%">
            <el-option
              v-for="s in subjects"
              :key="s.id"
              :label="s.name"
              :value="s.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="form.parentId ? '细分名称' : '学科名称'" prop="name">
          <el-input
            v-model="form.name"
            maxlength="20"
            show-word-limit
            :placeholder="form.parentId ? '例如：数据结构' : '例如：计算机'"
          />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="80"
            show-word-limit
            placeholder="简要说明用途（可选）"
          />
        </el-form-item>
        <el-form-item label="颜色" prop="color">
          <div class="color-row">
            <button
              v-for="c in colorOptions"
              :key="c"
              type="button"
              class="color-chip"
              :class="{ active: form.color === c }"
              :style="{ background: c }"
              @click="form.color = c"
            />
            <el-color-picker v-model="form.color" size="small" />
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  buildCategoryTree,
  deleteCategoryApi,
  fetchCategoryList,
  getSubjects,
  saveCategoryApi,
  type CategoryTreeNode,
  type NoteCategory,
} from '@/api/category'

const colorOptions = ['#1677ff', '#6d28d9', '#0ea5e9', '#10b981', '#f59e0b', '#ef4444', '#ec4899', '#8b5cf6']

const loading = ref(false)
const saving = ref(false)
const flatList = ref<NoteCategory[]>([])
const dialogVisible = ref(false)
const editingId = ref<string>()
const formMode = ref<'subject' | 'topic' | 'edit'>('subject')
const formRef = ref<FormInstance>()

const form = reactive({
  name: '',
  description: '',
  color: colorOptions[0],
  parentId: null as string | null,
})

const tree = computed<CategoryTreeNode[]>(() => buildCategoryTree(flatList.value))
const subjects = computed(() => getSubjects(flatList.value))

const dialogTitle = computed(() => {
  if (formMode.value === 'edit') return editingParentId.value ? '编辑细分' : '编辑学科'
  return formMode.value === 'topic' ? '新建细分' : '新建学科'
})

const editingParentId = ref<string | null>(null)

const rules: FormRules = {
  name: [
    { required: true, message: '请输入名称', trigger: 'blur' },
    { min: 1, max: 20, message: '名称长度 1-20 字', trigger: 'blur' },
  ],
  parentId: [
    {
      validator: (_r, v, cb) => {
        if (formMode.value === 'topic' && !v) cb(new Error('请选择所属学科'))
        else cb()
      },
      trigger: 'change',
    },
  ],
}

function formatDate(iso: string) {
  return new Date(iso).toLocaleDateString('zh-CN')
}

async function loadList() {
  loading.value = true
  try {
    const res = await fetchCategoryList()
    flatList.value = res.data
  } finally {
    loading.value = false
  }
}

function openCreateSubject() {
  formMode.value = 'subject'
  editingId.value = undefined
  editingParentId.value = null
  form.name = ''
  form.description = ''
  form.parentId = null
  form.color = colorOptions[subjects.value.length % colorOptions.length]
  dialogVisible.value = true
}

function openCreateTopic(subjectId?: string) {
  formMode.value = 'topic'
  editingId.value = undefined
  editingParentId.value = null
  form.name = ''
  form.description = ''
  form.parentId = subjectId || subjects.value[0]?.id || null
  const parent = subjects.value.find((s) => s.id === form.parentId)
  form.color = parent?.color || colorOptions[0]
  dialogVisible.value = true
}

function openEdit(row: NoteCategory | Record<string, unknown>) {
  const item = row as NoteCategory
  formMode.value = 'edit'
  editingId.value = item.id
  editingParentId.value = item.parentId
  form.name = item.name
  form.description = item.description
  form.color = item.color
  form.parentId = item.parentId
  dialogVisible.value = true
}

function resetForm() {
  formRef.value?.resetFields()
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate()
  saving.value = true
  try {
    await saveCategoryApi({
      id: editingId.value,
      name: form.name,
      description: form.description,
      color: form.color,
      parentId: formMode.value === 'edit' ? editingParentId.value : form.parentId,
    })
    ElMessage.success('已保存')
    dialogVisible.value = false
    await loadList()
  } catch (e) {
    ElMessage.error((e as Error).message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function handleDelete(row: NoteCategory | Record<string, unknown>) {
  const item = row as NoteCategory
  const label = item.parentId ? '细分' : '学科'
  try {
    await ElMessageBox.confirm(`确定删除${label}「${item.name}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
    })
    await deleteCategoryApi(item.id)
    ElMessage.success('已删除')
    await loadList()
  } catch (e) {
    if (e === 'cancel' || e === 'close') return
    ElMessage.error((e as Error).message || '删除失败')
  }
}

onMounted(loadList)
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
  margin-bottom: 18px;
}

.head-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

h2 {
  margin-bottom: 8px;
}

.desc {
  color: var(--color-text-secondary);
  font-size: 14px;
}

.name-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.color-dot {
  display: inline-block;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  box-shadow: inset 0 0 0 1px rgba(0, 0, 0, 0.08);
}

.level-tag {
  font-size: 11px;
  line-height: 1;
  padding: 3px 6px;
  border-radius: 4px;
  font-weight: 600;

  &.subject {
    background: #e6f4ff;
    color: #1677ff;
  }

  &.topic {
    background: #f3e8ff;
    color: #6d28d9;
  }
}

.color-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.color-chip {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
  padding: 0;

  &.active {
    box-shadow: 0 0 0 2px #fff, 0 0 0 4px currentColor;
    border-color: #fff;
    outline: 2px solid rgba(15, 23, 42, 0.25);
  }
}
</style>
