<template>
  <div class="page-container">
    <div class="card panel">
      <div class="panel-head">
        <div>
          <h2>日志中心</h2>
          <p class="desc">
            管理员专属。基于 AOP + SpEL 自动采集操作审计（谁 / 何时 / 何处 / 做了什么 / 结果 / 耗时），
            支持检索、趋势统计、模块分布、活跃用户、慢操作分析、CSV 导出，以及服务端日志文件在线查看。
          </p>
        </div>
      </div>

      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <!-- ============ 操作日志 ============ -->
        <el-tab-pane label="操作日志" name="operation">
          <div class="stat-row">
            <div v-for="c in statCards" :key="c.label" class="stat-card">
              <div class="stat-label">{{ c.label }}</div>
              <div class="stat-value" :class="c.warn ? 'warn' : ''">{{ c.value }}</div>
            </div>
          </div>

          <div class="chart-row">
            <div class="chart-block">
              <div class="chart-title">
                近
                <el-select v-model="statDays" size="small" style="width: 80px" @change="loadStats">
                  <el-option :value="7" label="7 天" />
                  <el-option :value="14" label="14 天" />
                  <el-option :value="30" label="30 天" />
                </el-select>
                操作趋势
              </div>
              <div ref="trendRef" class="chart" />
            </div>
            <div class="chart-block">
              <div class="chart-title">操作类型分布</div>
              <div ref="typeRef" class="chart" />
            </div>
            <div class="chart-block">
              <div class="chart-title">模块分布</div>
              <div ref="moduleRef" class="chart" />
            </div>
          </div>

          <div class="insight-row">
            <div class="insight-block">
              <div class="chart-title">活跃用户 TOP</div>
              <el-table :data="stats?.topUsers || []" size="small" stripe max-height="260" empty-text="暂无">
                <el-table-column type="index" width="48" />
                <el-table-column prop="name" label="用户" min-width="120" show-overflow-tooltip />
                <el-table-column prop="value" label="操作数" width="90" align="right" />
              </el-table>
            </div>
            <div class="insight-block">
              <div class="chart-title">最慢操作 TOP</div>
              <el-table
                :data="stats?.slowest || []"
                size="small"
                stripe
                max-height="260"
                empty-text="暂无"
                @row-click="openSlowDetail"
              >
                <el-table-column prop="action" label="操作" min-width="160" show-overflow-tooltip />
                <el-table-column prop="username" label="用户" width="100" show-overflow-tooltip />
                <el-table-column label="耗时" width="90" align="right">
                  <template #default="{ row }">
                    <span class="slow">{{ row.costMs }} ms</span>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </div>

          <div class="toolbar">
            <el-input
              v-model="query.keyword"
              clearable
              placeholder="关键字：操作 / 路径 / 用户 / 入参 / 错误"
              style="width: 260px"
              @keyup.enter="search"
            />
            <el-select v-model="query.module" clearable filterable placeholder="模块" style="width: 140px">
              <el-option v-for="m in options.modules" :key="m" :label="m" :value="m" />
            </el-select>
            <el-select v-model="query.opType" clearable placeholder="操作类型" style="width: 130px">
              <el-option v-for="t in options.types" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
            <el-select v-model="query.success" clearable placeholder="结果" style="width: 100px">
              <el-option label="成功" :value="true" />
              <el-option label="失败" :value="false" />
            </el-select>
            <el-input v-model="query.username" clearable placeholder="用户名" style="width: 130px" />
            <el-input v-model="query.ip" clearable placeholder="IP" style="width: 130px" />
            <el-input v-model="query.traceId" clearable placeholder="traceId" style="width: 160px" />
            <el-date-picker
              v-model="timeRange"
              type="datetimerange"
              range-separator="至"
              start-placeholder="开始时间"
              end-placeholder="结束时间"
              value-format="YYYY-MM-DD HH:mm:ss"
              style="width: 360px"
            />
            <el-button type="primary" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
            <el-button @click="refreshAll">刷新</el-button>
            <el-button :loading="exporting" @click="doExport">导出 CSV</el-button>
            <el-button type="danger" plain @click="doClean">清理历史</el-button>
          </div>

          <el-table v-loading="loading" :data="rows" stripe size="small" @row-click="openDetail">
            <el-table-column label="时间" width="172">
              <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="用户" width="120">
              <template #default="{ row }">
                <div class="user-cell">
                  <span>{{ row.username }}</span>
                  <el-tag v-if="row.role" size="small" effect="plain" round>{{ row.role }}</el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="module" label="模块" width="100" />
            <el-table-column label="类型" width="80">
              <template #default="{ row }">
                <el-tag :type="typeColor(row.opType)" size="small" effect="light">
                  {{ typeLabel(row.opType) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="action" label="操作" min-width="200" show-overflow-tooltip />
            <el-table-column label="请求" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="method" :class="row.httpMethod">{{ row.httpMethod }}</span>
                {{ row.uri }}
              </template>
            </el-table-column>
            <el-table-column prop="targetId" label="对象" width="120" show-overflow-tooltip />
            <el-table-column label="结果" width="80">
              <template #default="{ row }">
                <el-tag :type="row.success ? 'success' : 'danger'" size="small" effect="light" round>
                  {{ row.success ? '成功' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="80" align="right">
              <template #default="{ row }">
                <span :class="{ slow: row.costMs >= 1000 }">{{ row.costMs }} ms</span>
              </template>
            </el-table-column>
            <el-table-column prop="ip" label="IP" width="120" />
          </el-table>

          <div class="pager">
            <el-pagination
              v-model:current-page="query.page"
              v-model:page-size="query.pageSize"
              :total="total"
              :page-sizes="[20, 50, 100, 200]"
              layout="total, sizes, prev, pager, next"
              background
              @change="load"
            />
          </div>
        </el-tab-pane>

        <!-- ============ 系统日志文件 ============ -->
        <el-tab-pane label="系统日志文件" name="files">
          <div class="file-layout">
            <div class="file-list">
              <div
                v-for="f in files"
                :key="f.name"
                class="file-item"
                :class="{ active: f.name === currentFile }"
                @click="selectFile(f.name)"
              >
                <div class="file-name">{{ f.name }}</div>
                <div class="file-desc">{{ f.description }}</div>
                <div class="file-meta">{{ formatSize(f.size) }} · {{ formatTime(f.modifiedAt) }}</div>
              </div>
              <el-empty v-if="!files.length" description="暂无日志文件" :image-size="60" />
            </div>

            <div class="file-viewer">
              <div class="toolbar">
                <el-select v-model="tailLevel" clearable placeholder="级别" style="width: 110px">
                  <el-option v-for="l in levels" :key="l" :label="l" :value="l" />
                </el-select>
                <el-input
                  v-model="tailKeyword"
                  clearable
                  placeholder="关键字过滤（如 traceId / 用户名 / 路径）"
                  style="width: 300px"
                  @keyup.enter="loadTail"
                />
                <el-select v-model="tailLines" style="width: 120px">
                  <el-option :value="200" label="最近 200 行" />
                  <el-option :value="500" label="最近 500 行" />
                  <el-option :value="1000" label="最近 1000 行" />
                  <el-option :value="2000" label="最近 2000 行" />
                </el-select>
                <el-button type="primary" :disabled="!currentFile" @click="loadTail">刷新</el-button>
                <el-switch v-model="autoRefresh" active-text="自动刷新(5s)" @change="toggleAuto" />
                <el-button :disabled="!currentFile" @click="downloadCurrent">下载</el-button>
              </div>
              <pre ref="tailRef" v-loading="tailLoading" class="tail-box"><template
                v-for="(line, i) in tailLines_"
                :key="i"
              ><span :class="lineClass(line)">{{ line }}</span>
</template></pre>
              <div v-if="tailInfo" class="tail-info">
                共显示 {{ tailLines_.length }} 行
                <span v-if="tailInfo.truncated">（文件较大，仅读取末尾 4MB）</span>
              </div>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- ============ 详情抽屉 ============ -->
    <el-drawer v-model="drawerVisible" title="操作日志详情" size="560px" destroy-on-close>
      <div v-loading="detailLoading">
        <el-descriptions v-if="detail" :column="1" border size="small">
          <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="时间">{{ formatTime(detail.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="traceId">
            <span class="mono">{{ detail.traceId }}</span>
            <el-button v-if="detail.traceId" link type="primary" @click="searchByTrace(detail.traceId)">
              查同链路
            </el-button>
          </el-descriptions-item>
          <el-descriptions-item label="用户">
            {{ detail.username }}（{{ detail.role || '-' }}）{{ detail.userId || '' }}
          </el-descriptions-item>
          <el-descriptions-item label="模块 / 类型">
            {{ detail.module }} / {{ typeLabel(detail.opType) }}
          </el-descriptions-item>
          <el-descriptions-item label="操作">{{ detail.action }}</el-descriptions-item>
          <el-descriptions-item label="请求">
            <span class="mono">{{ detail.httpMethod }} {{ detail.uri }}{{ detail.queryString ? '?' + detail.queryString : '' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="操作对象">{{ detail.targetId || '-' }}</el-descriptions-item>
          <el-descriptions-item label="处理方法"><span class="mono">{{ detail.handler }}</span></el-descriptions-item>
          <el-descriptions-item label="结果">
            <el-tag :type="detail.success ? 'success' : 'danger'" size="small">
              {{ detail.success ? '成功' : '失败' }}
            </el-tag>
            返回码 {{ detail.resultCode ?? '-' }} · 耗时 {{ detail.costMs }} ms
          </el-descriptions-item>
          <el-descriptions-item label="返回摘要">{{ detail.resultSummary || '-' }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.errorMessage" label="错误信息">
            <span class="err">{{ detail.errorMessage }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="IP">{{ detail.ip }}</el-descriptions-item>
          <el-descriptions-item label="User-Agent">
            <span class="mono small">{{ detail.userAgent }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <template v-if="detail">
          <h4 class="sub-title">请求入参（已脱敏）</h4>
          <pre class="json-box">{{ prettyJson(detail.params) }}</pre>
          <template v-if="detail.errorStack">
            <h4 class="sub-title">异常堆栈</h4>
            <pre class="json-box err">{{ detail.errorStack }}</pre>
          </template>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as echarts from 'echarts'
import type { ECharts } from 'echarts'
import {
  cleanOperationLogs,
  downloadLogFile,
  exportOperationLogs,
  fetchLogFiles,
  fetchLogOptions,
  fetchLogStats,
  fetchLogTail,
  fetchOperationLogDetail,
  fetchOperationLogs,
  type LogFileInfo,
  type LogOptions,
  type LogStats,
  type LogTail,
  type OperationLogQuery,
  type OperationLogRow,
} from '@/api/log'

const activeTab = ref('operation')

/* ---------------- 操作日志 ---------------- */
const loading = ref(false)
const rows = ref<OperationLogRow[]>([])
const total = ref(0)
const exporting = ref(false)
const timeRange = ref<[string, string] | null>(null)
const options = reactive<LogOptions>({ modules: [], types: [] })
const stats = ref<LogStats | null>(null)
const statDays = ref(7)

const query = reactive<OperationLogQuery>({
  page: 1,
  pageSize: 20,
  keyword: '',
  module: '',
  opType: '',
  success: '',
  username: '',
  ip: '',
  traceId: '',
})

const statCards = computed(() => {
  const s = stats.value
  return [
    { label: '日志总数', value: s ? s.total : '-' },
    { label: '今日操作', value: s ? s.todayCount : '-' },
    { label: '今日失败', value: s ? s.todayFailed : '-', warn: !!s && s.todayFailed > 0 },
    { label: `近 ${statDays.value} 天活跃用户`, value: s ? s.activeUsers : '-' },
    { label: '平均耗时', value: s ? `${s.avgCostMs} ms` : '-' },
    {
      label: '入库队列',
      value: s ? `${s.queueSize}${s.dropped > 0 ? ` / 丢 ${s.dropped}` : ''}` : '-',
      warn: !!s && s.dropped > 0,
    },
  ]
})

function buildQuery(): OperationLogQuery {
  return {
    ...query,
    startTime: timeRange.value?.[0] || '',
    endTime: timeRange.value?.[1] || '',
  }
}

async function load() {
  loading.value = true
  try {
    const res = await fetchOperationLogs(buildQuery())
    rows.value = res.data.list || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

function reset() {
  Object.assign(query, {
    page: 1,
    keyword: '',
    module: '',
    opType: '',
    success: '',
    username: '',
    ip: '',
    traceId: '',
  })
  timeRange.value = null
  load()
}

async function loadOptions() {
  const res = await fetchLogOptions()
  options.modules = res.data.modules
  options.types = res.data.types
}

async function loadStats() {
  const res = await fetchLogStats(statDays.value)
  stats.value = res.data
  await nextTick()
  renderCharts()
}

function refreshAll() {
  load()
  loadStats()
  loadOptions()
}

async function doExport() {
  exporting.value = true
  try {
    await exportOperationLogs(buildQuery())
    ElMessage.success('已导出（最多 1 万条，按当前筛选条件）')
  } catch (e) {
    ElMessage.error((e as Error).message || '导出失败')
  } finally {
    exporting.value = false
  }
}

async function doClean() {
  try {
    const { value } = await ElMessageBox.prompt(
      '请输入要保留的天数：删除早于该天数的操作日志；输入 0 表示清空全部。此操作不可恢复，且本身会被记录。',
      '清理历史日志',
      {
        inputValue: '30',
        inputPattern: /^\d{1,4}$/,
        inputErrorMessage: '请输入非负整数',
        confirmButtonText: '确认清理',
        type: 'warning',
      },
    )
    const res = await cleanOperationLogs(Number(value))
    ElMessage.success(`已清理 ${res.data.deleted} 条`)
    refreshAll()
  } catch {
    /* 取消或失败（失败已由拦截器提示） */
  }
}

/* ---------- 详情 ---------- */
const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<OperationLogRow | null>(null)

async function openDetail(row: OperationLogRow) {
  drawerVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const res = await fetchOperationLogDetail(row.id)
    detail.value = res.data
  } finally {
    detailLoading.value = false
  }
}

function searchByTrace(traceId: string) {
  drawerVisible.value = false
  reset()
  query.traceId = traceId
  load()
}

function prettyJson(text?: string | null) {
  if (!text) return '（无）'
  try {
    return JSON.stringify(JSON.parse(text), null, 2)
  } catch {
    return text
  }
}

/* ---------- 展示辅助 ---------- */
const TYPE_COLORS: Record<string, 'success' | 'warning' | 'danger' | 'info' | 'primary'> = {
  QUERY: 'info',
  CREATE: 'success',
  SAVE: 'success',
  UPDATE: 'warning',
  DELETE: 'danger',
  LOGIN: 'primary',
  LOGOUT: 'info',
  REGISTER: 'success',
  UPLOAD: 'primary',
  DOWNLOAD: 'primary',
  IMPORT: 'warning',
  EXPORT: 'warning',
  REVIEW: 'warning',
  AI: 'primary',
  SECURITY: 'danger',
  SYSTEM: 'info',
}

function typeColor(t: string) {
  return TYPE_COLORS[t] || 'info'
}

function typeLabel(t: string) {
  return options.types.find((x) => x.value === t)?.label || t
}

function formatTime(t?: string) {
  return t ? t.replace('T', ' ').slice(0, 23) : ''
}

function formatSize(n: number) {
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${(n / 1024 / 1024).toFixed(1)} MB`
}

/* ---------- 图表 ---------- */
const trendRef = ref<HTMLDivElement>()
const typeRef = ref<HTMLDivElement>()
const moduleRef = ref<HTMLDivElement>()
let trendChart: ECharts | null = null
let typeChart: ECharts | null = null
let moduleChart: ECharts | null = null

function renderCharts() {
  const s = stats.value
  if (!s) return
  if (trendRef.value) {
    trendChart = trendChart || echarts.init(trendRef.value)
    trendChart.setOption({
      color: ['#1677ff', '#f56c6c'],
      tooltip: { trigger: 'axis' },
      legend: { data: ['操作数', '失败数'], bottom: 0 },
      grid: { left: 40, right: 16, top: 20, bottom: 40 },
      xAxis: { type: 'category', data: s.trend.map((t) => t.date.slice(5)) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        { name: '操作数', type: 'line', smooth: true, areaStyle: { opacity: 0.12 }, data: s.trend.map((t) => t.total) },
        { name: '失败数', type: 'bar', barMaxWidth: 16, data: s.trend.map((t) => t.failed) },
      ],
    })
  }
  if (typeRef.value) {
    typeChart = typeChart || echarts.init(typeRef.value)
    typeChart.setOption({
      tooltip: { trigger: 'item' },
      legend: { bottom: 0, type: 'scroll' },
      series: [
        {
          type: 'pie',
          radius: ['40%', '68%'],
          center: ['50%', '45%'],
          label: { formatter: '{b}: {c}' },
          data: s.byType.map((t) => ({ name: typeLabel(t.name), value: t.value })),
        },
      ],
    })
  }
  if (moduleRef.value) {
    moduleChart = moduleChart || echarts.init(moduleRef.value)
    const modules = [...(s.byModule || [])].reverse()
    moduleChart.setOption({
      color: ['#36cfc9'],
      tooltip: { trigger: 'axis' },
      grid: { left: 90, right: 24, top: 12, bottom: 28 },
      xAxis: { type: 'value', minInterval: 1 },
      yAxis: {
        type: 'category',
        data: modules.map((m) => m.name || '(未命名)'),
        axisLabel: { width: 80, overflow: 'truncate' },
      },
      series: [
        {
          type: 'bar',
          barMaxWidth: 18,
          data: modules.map((m) => m.value),
          label: { show: true, position: 'right', fontSize: 11 },
        },
      ],
    })
  }
}

function openSlowDetail(row: { id?: number }) {
  if (row?.id) openDetail({ id: row.id } as OperationLogRow)
}

function onResize() {
  trendChart?.resize()
  typeChart?.resize()
  moduleChart?.resize()
}

/* ---------------- 系统日志文件 ---------------- */
const files = ref<LogFileInfo[]>([])
const currentFile = ref('')
const tailLevel = ref('')
const tailKeyword = ref('')
const tailLines = ref(500)
const tailLoading = ref(false)
const tailInfo = ref<LogTail | null>(null)
const tailLines_ = ref<string[]>([])
const tailRef = ref<HTMLElement>()
const autoRefresh = ref(false)
const levels = ['ERROR', 'WARN', 'INFO', 'DEBUG']
let timer: number | undefined

async function loadFiles() {
  const res = await fetchLogFiles()
  files.value = res.data || []
  if (!currentFile.value && files.value.length) {
    selectFile(files.value[0].name)
  }
}

function selectFile(name: string) {
  currentFile.value = name
  loadTail()
}

async function loadTail() {
  if (!currentFile.value) return
  tailLoading.value = true
  try {
    const res = await fetchLogTail(currentFile.value, {
      lines: tailLines.value,
      keyword: tailKeyword.value,
      level: tailLevel.value,
    })
    tailInfo.value = res.data
    tailLines_.value = res.data.lines
    await nextTick()
    if (tailRef.value) tailRef.value.scrollTop = tailRef.value.scrollHeight
  } finally {
    tailLoading.value = false
  }
}

function lineClass(line: string) {
  if (/\bERROR\b/.test(line)) return 'l-error'
  if (/\bWARN\b/.test(line)) return 'l-warn'
  if (/\bDEBUG\b/.test(line)) return 'l-debug'
  return ''
}

function toggleAuto(on: string | number | boolean) {
  window.clearInterval(timer)
  if (on) timer = window.setInterval(loadTail, 5000)
}

async function downloadCurrent() {
  try {
    await downloadLogFile(currentFile.value)
  } catch (e) {
    ElMessage.error((e as Error).message || '下载失败')
  }
}

function onTabChange(name: string | number) {
  if (name === 'files') {
    loadFiles()
  } else {
    autoRefresh.value = false
    toggleAuto(false)
    nextTick(onResize)
  }
}

onMounted(async () => {
  window.addEventListener('resize', onResize)
  await Promise.all([loadOptions(), load()])
  loadStats()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  window.clearInterval(timer)
  trendChart?.dispose()
  typeChart?.dispose()
  moduleChart?.dispose()
})
</script>

<style scoped lang="scss">
.panel {
  padding: 20px 24px;
}

h2 {
  margin-bottom: 8px;
}

.desc {
  color: var(--color-text-secondary);
  margin-bottom: 12px;
  font-size: 14px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat-card {
  padding: 14px 16px;
  border-radius: 12px;
  background: #f5f8ff;
  border: 1px solid #e6eeff;
}

.stat-label {
  font-size: 12px;
  color: var(--color-text-secondary);
}

.stat-value {
  margin-top: 6px;
  font-size: 24px;
  font-weight: 700;

  &.warn {
    color: #f56c6c;
  }
}

.chart-row {
  display: grid;
  grid-template-columns: 1.4fr 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.insight-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.insight-block {
  border: 1px solid #ebeef5;
  border-radius: 12px;
  padding: 12px 14px;
}

.insight-block .chart-title {
  margin-bottom: 8px;
}

@media (max-width: 1100px) {
  .stat-row {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .chart-row,
  .insight-row {
    grid-template-columns: 1fr;
  }
}

.chart-block {
  border: 1px solid #ebeef5;
  border-radius: 12px;
  padding: 12px 14px;
}

.chart-title {
  font-size: 14px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.chart {
  height: 220px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  align-items: center;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.method {
  display: inline-block;
  min-width: 42px;
  margin-right: 4px;
  font-weight: 600;
  font-size: 12px;
  color: #909399;

  &.POST {
    color: #67c23a;
  }
  &.PUT {
    color: #e6a23c;
  }
  &.DELETE {
    color: #f56c6c;
  }
  &.GET {
    color: #409eff;
  }
}

.slow {
  color: #f56c6c;
  font-weight: 600;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

:deep(.el-table__row) {
  cursor: pointer;
}

.file-layout {
  display: grid;
  grid-template-columns: 240px 1fr;
  gap: 16px;
}

.file-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 640px;
  overflow: auto;
}

.file-item {
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid #ebeef5;
  cursor: pointer;
  transition: all 0.2s ease;

  &:hover {
    background: #f5f8ff;
  }

  &.active {
    border-color: #1677ff;
    background: #e6f4ff;
  }
}

.file-name {
  font-weight: 600;
  font-family: Consolas, monospace;
}

.file-desc {
  font-size: 12px;
  color: var(--color-text-secondary);
  margin: 2px 0;
}

.file-meta {
  font-size: 12px;
  color: #a8abb2;
}

.file-viewer {
  min-width: 0;
}

.tail-box {
  height: 560px;
  overflow: auto;
  margin: 0;
  padding: 12px 14px;
  border-radius: 10px;
  background: #1a1b26;
  color: #d5d8e0;
  font-family: 'Cascadia Code', Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;

  .l-error {
    color: #ff7875;
  }
  .l-warn {
    color: #ffc069;
  }
  .l-debug {
    color: #8c8fa3;
  }
}

.tail-info {
  margin-top: 8px;
  font-size: 12px;
  color: var(--color-text-secondary);
}

.mono {
  font-family: Consolas, monospace;
  font-size: 12px;
  word-break: break-all;

  &.small {
    font-size: 11px;
  }
}

.err {
  color: #f56c6c;
}

.sub-title {
  margin: 18px 0 8px;
  font-size: 14px;
}

.json-box {
  margin: 0;
  padding: 10px 12px;
  max-height: 300px;
  overflow: auto;
  border-radius: 8px;
  background: #f5f7fa;
  font-family: Consolas, monospace;
  font-size: 12px;
  white-space: pre-wrap;
  word-break: break-all;

  &.err {
    background: #fff1f0;
    color: #cf1322;
  }
}
</style>
