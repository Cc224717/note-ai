<template>
  <div class="page-container">
    <div class="stats">
      <div v-for="item in cards" :key="item.label" class="card stat-card">
        <p class="label">{{ item.label }}</p>
        <p class="value">{{ item.value }}</p>
      </div>
    </div>

    <div class="card panel">
      <h2>数据看板</h2>
      <p class="desc">
        指标、近 7 日趋势、审核分布、分类占比与热门笔记均为真实接口数据。
        <span v-if="redisWarning" class="warn">（热门榜：{{ redisWarning }}）</span>
      </p>

      <div class="charts">
        <div class="chart-block">
          <h3>近 7 日新增趋势</h3>
          <div ref="trendRef" class="chart" />
        </div>
        <div class="chart-block">
          <h3>内容审核分布</h3>
          <div ref="pieRef" class="chart" />
        </div>
        <div class="chart-block wide">
          <h3>笔记分类占比</h3>
          <div ref="barRef" class="chart" />
        </div>
      </div>

      <div class="hot-block">
        <h3>热门笔记 TOP</h3>
        <el-table v-if="hotNotes.length" :data="hotNotes" stripe size="small">
          <el-table-column type="index" label="#" width="50" />
          <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
          <el-table-column label="作者" width="120">
            <template #default="{ row }">{{ row.author?.name || '-' }}</template>
          </el-table-column>
          <el-table-column label="学科" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.topic ? `${row.subject} / ${row.topic}` : row.subject || '-' }}
            </template>
          </el-table-column>
          <el-table-column prop="hotScore" label="热度" width="90" />
        </el-table>
        <el-empty v-else description="暂无热门数据（需 Redis 与浏览量）" :image-size="64" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import type { ECharts, EChartsOption } from 'echarts'
import { fetchAdminDashboard, type AdminDashboardData } from '@/api/admin'
import type { NoteItem } from '@/api/note'

const cards = ref([
  { label: '总用户', value: '-' },
  { label: '学生数', value: '-' },
  { label: '笔记总数', value: '-' },
  { label: '已发布', value: '-' },
  { label: '待审核', value: '-' },
])

const hotNotes = ref<Array<NoteItem & { hotScore?: number }>>([])
const redisWarning = ref('')

const trendRef = ref<HTMLDivElement>()
const pieRef = ref<HTMLDivElement>()
const barRef = ref<HTMLDivElement>()

let trendChart: ECharts | null = null
let pieChart: ECharts | null = null
let barChart: ECharts | null = null

function trendOption(days: string[], users: number[], notes: number[]): EChartsOption {
  return {
    color: ['#1677ff', '#52c41a'],
    tooltip: { trigger: 'axis' },
    legend: { data: ['新增用户', '新增笔记'], bottom: 0 },
    grid: { left: 40, right: 20, top: 30, bottom: 48 },
    xAxis: { type: 'category', data: days, boundaryGap: false },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { type: 'dashed' } },
    },
    series: [
      {
        name: '新增用户',
        type: 'line',
        smooth: true,
        areaStyle: { opacity: 0.12 },
        data: users,
      },
      {
        name: '新增笔记',
        type: 'line',
        smooth: true,
        areaStyle: { opacity: 0.1 },
        data: notes,
      },
    ],
  }
}

function pieOption(
  pending: number,
  published: number,
  rejected: number,
  offline: number,
): EChartsOption {
  return {
    color: ['#faad14', '#52c41a', '#ff4d4f', '#8c8c8c'],
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [
      {
        name: '审核状态',
        type: 'pie',
        radius: ['42%', '68%'],
        center: ['50%', '44%'],
        label: { formatter: '{b}\n{d}%' },
        data: [
          { name: '待审核', value: pending },
          { name: '已通过', value: published },
          { name: '已驳回', value: rejected },
          { name: '已下架', value: offline },
        ],
      },
    ],
  }
}

function barOption(names: string[], values: number[]): EChartsOption {
  return {
    color: ['#1677ff'],
    tooltip: { trigger: 'axis' },
    grid: { left: 48, right: 20, top: 24, bottom: 36 },
    xAxis: {
      type: 'category',
      data: names.length ? names : ['暂无数据'],
      axisLabel: { interval: 0, rotate: names.length > 6 ? 20 : 0 },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { type: 'dashed' } },
    },
    series: [
      {
        name: '笔记数',
        type: 'bar',
        barWidth: 28,
        itemStyle: {
          borderRadius: [6, 6, 0, 0],
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: '#69b1ff' },
            { offset: 1, color: '#1677ff' },
          ]),
        },
        data: values.length ? values : [0],
      },
    ],
  }
}

function initCharts() {
  if (trendRef.value) {
    trendChart = echarts.init(trendRef.value)
    trendChart.setOption(trendOption(['-'], [0], [0]))
  }
  if (pieRef.value) {
    pieChart = echarts.init(pieRef.value)
    pieChart.setOption(pieOption(0, 0, 0, 0))
  }
  if (barRef.value) {
    barChart = echarts.init(barRef.value)
    barChart.setOption(barOption([], []))
  }
}

function onResize() {
  trendChart?.resize()
  pieChart?.resize()
  barChart?.resize()
}

function applyDashboard(d: AdminDashboardData) {
  cards.value = [
    { label: '总用户', value: String(d.userCount ?? 0) },
    { label: '学生数', value: String(d.studentCount ?? 0) },
    { label: '笔记总数', value: String(d.noteCount ?? 0) },
    { label: '已发布', value: String(d.publishedCount ?? 0) },
    { label: '待审核', value: String(d.pendingCount ?? 0) },
  ]

  const days = d.trend?.days?.length ? d.trend.days : ['-']
  const users = d.trend?.newUsers?.length ? d.trend.newUsers : [0]
  const notes = d.trend?.newNotes?.length ? d.trend.newNotes : [0]
  trendChart?.setOption(trendOption(days, users, notes), true)

  pieChart?.setOption(
    pieOption(
      d.pendingCount ?? 0,
      d.publishedCount ?? 0,
      d.rejectedCount ?? 0,
      d.offlineCount ?? 0,
    ),
    true,
  )

  const cats = d.categoryStats || []
  barChart?.setOption(
    barOption(
      cats.map((c) => c.name),
      cats.map((c) => c.value),
    ),
    true,
  )

  hotNotes.value = d.hotNotes || []
  redisWarning.value = d.redisWarning || ''
}

async function loadStats() {
  try {
    const res = await fetchAdminDashboard()
    applyDashboard(res.data || ({} as AdminDashboardData))
  } catch {
    // 错误提示由 request 拦截器处理
  }
}

onMounted(() => {
  initCharts()
  loadStats()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
  pieChart?.dispose()
  barChart?.dispose()
  trendChart = null
  pieChart = null
  barChart = null
})
</script>

<style scoped lang="scss">
.stats {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;
  margin-bottom: 16px;
}

.stat-card {
  padding: 18px 20px;

  .label {
    color: var(--color-text-secondary);
    font-size: 13px;
    margin-bottom: 8px;
  }

  .value {
    font-size: 28px;
    font-weight: 700;
    color: var(--color-primary);
  }
}

.panel {
  padding: 20px 24px;
}

h2 {
  margin-bottom: 8px;
}

.desc {
  color: var(--color-text-secondary);
  margin-bottom: 16px;
  font-size: 14px;
}

.warn {
  color: #d48806;
}

.charts {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 16px;
}

.chart-block {
  padding: 12px 8px 4px;
  border: 1px solid #eef2f7;
  border-radius: 12px;
  background: #fafcff;

  &.wide {
    grid-column: 1 / -1;
  }

  h3 {
    margin: 0 8px 4px;
    font-size: 14px;
    font-weight: 600;
    color: var(--color-text-primary, #1f2937);
  }
}

.chart {
  width: 100%;
  height: 280px;
}

.hot-block {
  margin-top: 16px;
  padding: 12px 8px 4px;
  border: 1px solid #eef2f7;
  border-radius: 12px;
  background: #fafcff;

  h3 {
    margin: 0 8px 12px;
    font-size: 14px;
    font-weight: 600;
  }
}

@media (max-width: 1100px) {
  .stats {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 900px) {
  .stats {
    grid-template-columns: repeat(2, 1fr);
  }

  .charts {
    grid-template-columns: 1fr;
  }
}
</style>
