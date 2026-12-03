<template>
  <div ref="wrapRef" class="kg-canvas">
    <svg ref="svgRef" class="kg-svg" />
    <div class="zoom-bar">
      <button type="button" title="放大" @click="zoomBy(1.2)">+</button>
      <button type="button" title="缩小" @click="zoomBy(0.8)">−</button>
      <button type="button" title="复位" @click="resetZoom">⟲</button>
    </div>
    <p class="hint">拖拽节点 · 松手惯性滑行后停下 · 滚轮缩放 · 空白处拖动画布</p>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as d3 from 'd3'
import type { GraphData, GraphLink, GraphNode, GraphNodeLabel } from '@/api/graph'

const props = defineProps<{
  data: GraphData | null
}>()

const emit = defineEmits<{
  nodeClick: [node: GraphNode]
}>()

type SimNode = GraphNode &
  d3.SimulationNodeDatum & {
    radius: number
    color: string
    fontSize: number
    displayName: string
  }
type SimLink = d3.SimulationLinkDatum<SimNode> & { relation: string; id: string }

const wrapRef = ref<HTMLDivElement>()
const svgRef = ref<SVGSVGElement>()

/** 固定层级大小：绿(Concept) < 紫(Section) < 蓝(Graph)，不随名称变长 */
const NODE_STYLE: Record<GraphNodeLabel, { radius: number; color: string; fontSize: number; maxChars: number }> = {
  Graph: { radius: 40, color: '#38bdf8', fontSize: 13, maxChars: 8 },
  Section: { radius: 28, color: '#a78bfa', fontSize: 11, maxChars: 6 },
  Concept: { radius: 20, color: '#34d399', fontSize: 10, maxChars: 5 },
}

/** 关系码 → 统一英文标签 */
const RELATION_LABEL: Record<string, string> = {
  contains: 'contains',
  related_to: 'related_to',
  related: 'related_to',
  precedes: 'precedes',
  prerequisite: 'prerequisite',
  depends_on: 'depends_on',
  contrasts_with: 'contrasts_with',
  derived_from: 'derived_from',
  applies_to: 'applies_to',
  part_of: 'part_of',
  defines: 'defines',
  example_of: 'example_of',
  uses: 'uses',
  包含: 'contains',
  关联: 'related_to',
  前置: 'precedes',
  对比: 'contrasts_with',
  推导: 'derived_from',
}

let simulation: d3.Simulation<SimNode, SimLink> | null = null
let zoomBehavior: d3.ZoomBehavior<SVGSVGElement, unknown> | null = null
let resizeObs: ResizeObserver | null = null
let zoomK = 1
let dragMoved = false
let dragLastX = 0
let dragLastY = 0
let dragLastT = 0
let dragVx = 0
let dragVy = 0
let coastRaf = 0
let coastNode: SimNode | null = null

function stopCoast() {
  if (coastRaf) {
    cancelAnimationFrame(coastRaf)
    coastRaf = 0
  }
  coastNode = null
}

/** 松手后手动惯性滑行：持续改 fx/fy，避免弹簧回弹，速度衰减后钉住 */
function startCoast(d: SimNode, vx0: number, vy0: number) {
  stopCoast()
  coastNode = d
  let vx = vx0
  let vy = vy0
  const friction = 0.9
  const stopSpeed = 0.18
  const maxSpeed = 28

  const speed0 = Math.hypot(vx, vy)
  if (speed0 < 0.35) {
    d.fx = d.x
    d.fy = d.y
    d.vx = 0
    d.vy = 0
    return
  }
  if (speed0 > maxSpeed) {
    const s = maxSpeed / speed0
    vx *= s
    vy *= s
  }

  const step = () => {
    if (coastNode !== d) return
    vx *= friction
    vy *= friction
    const x = (d.fx ?? d.x ?? 0) + vx
    const y = (d.fy ?? d.y ?? 0) + vy
    d.fx = x
    d.fy = y
    d.x = x
    d.y = y
    d.vx = vx
    d.vy = vy
    // 轻量唤醒模拟，让连线跟着走，但不靠力去推该节点
    if (simulation && simulation.alpha() < 0.08) {
      simulation.alpha(0.08).restart()
    }
    if (Math.hypot(vx, vy) < stopSpeed) {
      d.fx = d.x
      d.fy = d.y
      d.vx = 0
      d.vy = 0
      coastRaf = 0
      coastNode = null
      if (simulation) simulation.alphaTarget(0)
      return
    }
    coastRaf = requestAnimationFrame(step)
  }
  coastRaf = requestAnimationFrame(step)
}

function relationText(relation: string) {
  const key = String(relation || '').trim()
  if (!key) return 'related_to'
  return RELATION_LABEL[key] || RELATION_LABEL[key.toLowerCase()] || key
}

function truncateName(name: string, maxChars: number) {
  const text = String(name || '').trim() || '未命名'
  if (text.length <= maxChars) return text
  return `${text.slice(0, Math.max(1, maxChars - 1))}…`
}

function styleFor(label: GraphNodeLabel, name: string) {
  const meta = NODE_STYLE[label] || NODE_STYLE.Concept
  return {
    radius: meta.radius,
    color: meta.color,
    fontSize: meta.fontSize,
    displayName: truncateName(name, meta.maxChars),
  }
}

function clearSvg() {
  if (!svgRef.value) return
  d3.select(svgRef.value).selectAll('*').remove()
}

function destroySim() {
  stopCoast()
  simulation?.stop()
  simulation = null
}

function zoomBy(k: number) {
  if (!svgRef.value || !zoomBehavior) return
  d3.select(svgRef.value).transition().duration(200).call(zoomBehavior.scaleBy, k)
}

function resetZoom() {
  if (!svgRef.value || !zoomBehavior) return
  d3.select(svgRef.value).transition().duration(400).call(zoomBehavior.transform, d3.zoomIdentity)
}

function render() {
  const data = props.data
  const svgEl = svgRef.value
  const wrap = wrapRef.value
  if (!data || !svgEl || !wrap) return

  destroySim()
  clearSvg()
  zoomK = 1

  const width = wrap.clientWidth || 800
  const height = wrap.clientHeight || 600

  const nodes: SimNode[] = data.nodes.map((n) => {
    const style = styleFor(n.label, n.name)
    return {
      ...n,
      radius: style.radius,
      color: style.color,
      fontSize: style.fontSize,
      displayName: style.displayName,
    }
  })
  const nodeById = new Map(nodes.map((n) => [n.id, n]))
  const links: SimLink[] = data.links
    .filter((l) => nodeById.has(String(l.source)) && nodeById.has(String(l.target)))
    .map((l: GraphLink) => ({
      id: l.id,
      relation: l.relation,
      source: String(l.source),
      target: String(l.target),
    }))

  // 初始布局：章节围着主题；知识点靠近各自 related_to 的章节，避免绿点全挤中间
  const sections = nodes.filter((n) => n.label === 'Section')
  const concepts = nodes.filter((n) => n.label === 'Concept')
  const homeOf = new Map<string, string>()
  for (const l of links) {
    const s = nodeById.get(String(l.source))
    const t = nodeById.get(String(l.target))
    if (!s || !t) continue
    if (s.label === 'Section' && t.label === 'Concept' && l.relation === 'related_to') {
      if (!homeOf.has(t.id)) homeOf.set(t.id, s.id)
    }
  }

  nodes.forEach((n) => {
    if (n.label === 'Graph') {
      n.x = width / 2
      n.y = height / 2
      return
    }
    if (n.label === 'Section') {
      const i = sections.indexOf(n)
      const angle = (i / Math.max(sections.length, 1)) * Math.PI * 2 - Math.PI / 2
      const ring = Math.min(width, height) * 0.28
      n.x = width / 2 + Math.cos(angle) * ring
      n.y = height / 2 + Math.sin(angle) * ring
    }
  })

  const childrenCount = new Map<string, number>()
  concepts.forEach((n) => {
    const homeId = homeOf.get(n.id)
    const home = homeId ? nodeById.get(homeId) : null
    const idx = childrenCount.get(homeId || 'root') || 0
    childrenCount.set(homeId || 'root', idx + 1)
    if (home?.x != null && home?.y != null) {
      const angle = (idx / 4) * Math.PI * 2 + (sections.indexOf(home) || 0)
      n.x = home.x + Math.cos(angle) * 90
      n.y = home.y + Math.sin(angle) * 90
      return
    }
    const i = concepts.indexOf(n)
    const angle = (i / Math.max(concepts.length, 1)) * Math.PI * 2
    const ring = Math.min(width, height) * 0.4
    n.x = width / 2 + Math.cos(angle) * ring
    n.y = height / 2 + Math.sin(angle) * ring
  })

  const svg = d3
    .select(svgEl)
    .attr('width', width)
    .attr('height', height)
    .attr('viewBox', `0 0 ${width} ${height}`)

  const container = svg.append('g').attr('class', 'kg-zoom-layer')

  zoomBehavior = d3
    .zoom<SVGSVGElement, unknown>()
    .scaleExtent([0.1, 4])
    .filter((event) => {
      if (event.type === 'wheel') return true
      const target = event.target as Element | null
      if (target?.closest?.('.node')) return false
      return !event.ctrlKey && !event.button
    })
    .on('zoom', (event) => {
      container.attr('transform', event.transform)
      zoomK = event.transform.k
      container.selectAll<SVGTextElement, unknown>('.node-label').style('display', zoomK < 0.45 ? 'none' : '')
      container.selectAll<SVGTextElement, unknown>('.link-label').style('display', zoomK < 0.8 ? 'none' : '')
    })

  svg.call(zoomBehavior)
  svg.on('dblclick.zoom', null)

  const linkSel = container
    .append('g')
    .attr('class', 'links')
    .selectAll('line')
    .data(links)
    .join('line')
    .attr('class', 'link')
    .attr('stroke', 'rgba(148,163,184,0.55)')
    .attr('stroke-width', 2)
    .attr('stroke-opacity', 0.8)

  const linkLabelSel = container
    .append('g')
    .attr('class', 'link-labels')
    .selectAll('text')
    .data(links)
    .join('text')
    .attr('class', 'link-label')
    .attr('text-anchor', 'middle')
    .attr('dominant-baseline', 'middle')
    .attr('fill', '#94a3b8')
    .attr('font-size', 11)
    .attr('paint-order', 'stroke')
    .attr('stroke', 'rgba(15,23,42,0.92)')
    .attr('stroke-width', 3)
    .attr('pointer-events', 'none')
    .text((d) => relationText(d.relation))

  const nodeG = container
    .append('g')
    .attr('class', 'nodes')
    .selectAll<SVGGElement, SimNode>('g')
    .data(nodes)
    .join('g')
    .attr('class', 'node')
    .style('cursor', 'grab')
    .call(
      d3
        .drag<SVGGElement, SimNode>()
        .on('start', (event, d) => {
          event.sourceEvent?.stopPropagation?.()
          stopCoast()
          dragMoved = false
          dragVx = 0
          dragVy = 0
          dragLastX = event.x
          dragLastY = event.y
          dragLastT = performance.now()
          if (!event.active) simulation?.alphaTarget(0.2).restart()
          d.fx = d.x
          d.fy = d.y
          d3.select(event.currentTarget).style('cursor', 'grabbing')
        })
        .on('drag', (event, d) => {
          dragMoved = true
          const now = performance.now()
          const dt = Math.max(8, now - dragLastT)
          const rawVx = ((event.x - dragLastX) / dt) * 16
          const rawVy = ((event.y - dragLastY) / dt) * 16
          dragVx = dragVx * 0.3 + rawVx * 0.7
          dragVy = dragVy * 0.3 + rawVy * 0.7
          dragLastX = event.x
          dragLastY = event.y
          dragLastT = now
          d.fx = event.x
          d.fy = event.y
        })
        .on('end', (event, d) => {
          if (!event.active) simulation?.alphaTarget(0)
          d3.select(event.currentTarget).style('cursor', 'grab')
          // 有甩动速度 → 惯性缓冲滑行后再钉住；几乎静止 → 直接钉住
          const boost = Math.hypot(dragVx, dragVy) < 1 ? 1.1 : 1.8
          startCoast(d, dragVx * boost, dragVy * boost)
        }),
    )

  nodeG
    .append('circle')
    .attr('r', (d) => d.radius)
    .attr('fill', (d) => d.color)
    .attr('stroke', 'rgba(255,255,255,0.35)')
    .attr('stroke-width', (d) => (d.label === 'Graph' ? 2 : 1.5))
    .style('filter', (d) => `drop-shadow(0 0 ${d.label === 'Graph' ? 16 : 10}px ${d.color})`)

  nodeG
    .append('text')
    .attr('class', 'node-label')
    .attr('text-anchor', 'middle')
    .attr('dominant-baseline', 'middle')
    .attr('dy', '0.05em')
    .attr('fill', '#f8fafc')
    .attr('font-size', (d) => d.fontSize)
    .attr('font-weight', 700)
    .attr('paint-order', 'stroke')
    .attr('stroke', 'rgba(15,23,42,0.72)')
    .attr('stroke-width', 2.5)
    .attr('pointer-events', 'none')
    .text((d) => d.displayName)
    .append('title')
    .text((d) => d.name)

  nodeG
    .on('mouseover', function (_event, d) {
      d3.select(this).select('circle').attr('stroke', '#ffd700').attr('stroke-width', 3)
      const id = d.id
      linkSel
        .filter((l) => {
          const s = typeof l.source === 'object' ? (l.source as SimNode).id : String(l.source)
          const t = typeof l.target === 'object' ? (l.target as SimNode).id : String(l.target)
          return s === id || t === id
        })
        .attr('stroke', '#ff6b6b')
        .attr('stroke-width', 3)
        .classed('highlighted', true)
      linkLabelSel
        .filter((l) => {
          const s = typeof l.source === 'object' ? (l.source as SimNode).id : String(l.source)
          const t = typeof l.target === 'object' ? (l.target as SimNode).id : String(l.target)
          return s === id || t === id
        })
        .attr('fill', '#fda4af')
    })
    .on('mouseout', function (_event, d) {
      d3.select(this)
        .select('circle')
        .attr('stroke', 'rgba(255,255,255,0.35)')
        .attr('stroke-width', d.label === 'Graph' ? 2 : 1.5)
      linkSel
        .filter('.highlighted')
        .attr('stroke', 'rgba(148,163,184,0.55)')
        .attr('stroke-width', 2)
        .classed('highlighted', false)
      linkLabelSel.attr('fill', '#94a3b8')
    })
    .on('click', (event, d) => {
      event.stopPropagation()
      // 拖拽松手后的 click 忽略，避免误开卡片
      if (dragMoved) return
      emit('nodeClick', {
        id: d.id,
        name: d.name,
        label: d.label,
        level: d.level,
        desc: d.desc,
        noteId: d.noteId,
      })
    })

  simulation = d3
    .forceSimulation(nodes)
    .force(
      'link',
      d3
        .forceLink<SimNode, SimLink>(links)
        .id((d) => d.id)
        .distance((d) => {
          const s = d.source as SimNode
          const t = d.target as SimNode
          if (s?.label === 'Graph' || t?.label === 'Graph') return 200
          if (s?.label === 'Section' || t?.label === 'Section') return 150
          return 120
        })
        .strength(0.55),
    )
    .force('charge', d3.forceManyBody().strength(-420))
    .force('center', d3.forceCenter(width / 2, height / 2).strength(0.12))
    .force(
      'collide',
      d3
        .forceCollide<SimNode>()
        .radius((d) => d.radius + 14)
        .strength(0.9)
        .iterations(2),
    )
    .velocityDecay(0.32)
    .alpha(1)
    .alphaMin(0.001)
    .alphaDecay(0.028)

  simulation.on('tick', () => {
    linkSel
      .attr('x1', (d) => (d.source as SimNode).x ?? 0)
      .attr('y1', (d) => (d.source as SimNode).y ?? 0)
      .attr('x2', (d) => (d.target as SimNode).x ?? 0)
      .attr('y2', (d) => (d.target as SimNode).y ?? 0)

    if (zoomK >= 0.8) {
      linkLabelSel
        .attr('x', (d) => (((d.source as SimNode).x ?? 0) + ((d.target as SimNode).x ?? 0)) / 2)
        .attr('y', (d) => (((d.source as SimNode).y ?? 0) + ((d.target as SimNode).y ?? 0)) / 2)
        .style('opacity', (d) => {
          const s = d.source as SimNode
          const t = d.target as SimNode
          const dist = Math.hypot((s.x ?? 0) - (t.x ?? 0), (s.y ?? 0) - (t.y ?? 0))
          return dist < 70 ? 0 : 1
        })
    }

    nodeG.attr('transform', (d) => `translate(${d.x ?? 0},${d.y ?? 0})`)
  })

  // 预热若干帧，首屏就先散开，避免刷新瞬间糊成一团
  for (let i = 0; i < 100; i += 1) simulation.tick()
}

watch(
  () => props.data,
  () => render(),
  { deep: false },
)

onMounted(() => {
  render()
  if (wrapRef.value) {
    resizeObs = new ResizeObserver(() => {
      if (props.data) render()
    })
    resizeObs.observe(wrapRef.value)
  }
})

onBeforeUnmount(() => {
  destroySim()
  resizeObs?.disconnect()
  resizeObs = null
  zoomBehavior = null
})

defineExpose({ zoomBy, resetZoom })
</script>

<style scoped lang="scss">
.kg-canvas {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  touch-action: none;
  cursor: grab;
}

.kg-svg {
  display: block;
  width: 100%;
  height: 100%;
  background: transparent;
}

.zoom-bar {
  position: absolute;
  right: 16px;
  bottom: 56px;
  z-index: 3;
  display: flex;
  flex-direction: column;
  gap: 6px;

  button {
    width: 36px;
    height: 36px;
    border: 1px solid rgba(56, 189, 248, 0.35);
    border-radius: 10px;
    background: rgba(15, 23, 42, 0.82);
    color: #e2e8f0;
    font-size: 18px;
    line-height: 1;
    cursor: pointer;
    backdrop-filter: blur(8px);

    &:hover {
      border-color: rgba(56, 189, 248, 0.7);
      color: #38bdf8;
    }
  }
}

.hint {
  position: absolute;
  right: 16px;
  bottom: 18px;
  z-index: 3;
  margin: 0;
  padding: 6px 10px;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.7);
  border: 1px solid rgba(148, 163, 184, 0.25);
  color: rgba(226, 232, 240, 0.7);
  font-size: 12px;
  pointer-events: none;
}
</style>
