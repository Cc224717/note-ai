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
      <p class="desc">管理员专属页面。展示平台核心运营指标与趋势。</p>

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
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import type { ECharts, EChartsOption } from 'echarts'
import { fetchAdminDashboard } from '@/api/admin'

const cards = ref([
  { label: '总用户', value: '-' },
  { label: '笔记总数', value: '-' },
  { label: '已发布', value: '-' },
  { label: '待审核', value: '-' },
])

const trendRef = ref<HTMLDivElement>()
const pieRef = ref<HTMLDivElement>()
const barRef = ref<HTMLDivElement>()

let trendChart: ECharts | null = null
let pieChart: ECharts | null = null
let barChart: ECharts | null = null

const days = ['03-07', '03-08', '03-09', '03-10', '03-11', '03-12', '03-13']

function trendOption(): EChartsOption {
  return {
    color: ['#1677ff', '#52c41a'],
    tooltip: { trigger: 'axis' },
    legend: { data: ['新增用户', '新增笔记'], bottom: 0 },
    grid: { left: 40, right: 20, top: 30, bottom: 48 },
    xAxis: { type: 'category', data: days, boundaryGap: false },
    yAxis: { type: 'value', splitLine: { lineStyle: { type: 'dashed' } } },
    series: [
      {
        name: '新增用户',
        type: 'line',
        smooth: true,
        areaStyle: { opacity: 0.12 },
        data: [18, 22, 15, 28, 31, 24, 37],
      },
      {
        name: '新增笔记',
        type: 'line',
        smooth: true,
        areaStyle: { opacity: 0.1 },
        data: [46, 52, 41, 63, 58, 49, 72],
      },
    ],
  }
}

function pieOption(): EChartsOption {
  return {
    color: ['#faad14', '#52c41a', '#ff4d4f'],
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
          { name: '待审核', value: 12 },
          { name: '已通过', value: 86 },
          { name: '已驳回', value: 17 },
        ],
      },
    ],
  }
}

function barOption(): EChartsOption {
  return {
    color: ['#1677ff'],
    tooltip: { trigger: 'axis' },
    grid: { left: 48, right: 20, top: 24, bottom: 36 },
    xAxis: {
      type: 'category',
      data: ['算法', '数据结构', '操作系统', '网络', '数据库', 'AI'],
    },
    yAxis: { type: 'value', splitLine: { lineStyle: { type: 'dashed' } } },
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
        data: [1280, 960, 720, 640, 580, 1240],
      },
    ],
  }
}

function initCharts() {
  if (trendRef.value) {
    trendChart = echarts.init(trendRef.value)
    trendChart.setOption(trendOption())
  }
  if (pieRef.value) {
    pieChart = echarts.init(pieRef.value)
    pieChart.setOption(pieOption())
  }
  if (barRef.value) {
    barChart = echarts.init(barRef.value)
    barChart.setOption(barOption())
  }
}

function onResize() {
  trendChart?.resize()
  pieChart?.resize()
  barChart?.resize()
}

async function loadStats() {
  try {
    const res = await fetchAdminDashboard()
    const d = res.data || {}
    cards.value = [
      { label: '总用户', value: String(d.userCount ?? 0) },
      { label: '笔记总数', value: String(d.noteCount ?? 0) },
      { label: '已发布', value: String(d.publishedCount ?? 0) },
      { label: '待审核', value: String(d.pendingCount ?? 0) },
    ]
    if (pieChart) {
      pieChart.setOption({
        series: [
          {
            data: [
              { name: '待审核', value: d.pendingCount ?? 0 },
              { name: '已通过', value: d.publishedCount ?? 0 },
              { name: '已驳回', value: Math.max(0, (d.noteCount ?? 0) - (d.publishedCount ?? 0) - (d.pendingCount ?? 0)) },
            ],
          },
        ],
      })
    }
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
  grid-template-columns: repeat(4, 1fr);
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

@media (max-width: 900px) {
  .stats {
    grid-template-columns: repeat(2, 1fr);
  }

  .charts {
    grid-template-columns: 1fr;
  }
}
</style>
