/**
 * 从笔记 Markdown 构建知识点图谱。
 * 节点层级参考 StudyAI KG：Graph(核心) / Section(章节) / Concept(知识点)
 *
 * 关系约定：
 * - Graph → Section：contains（主题包含章节）
 * - Section → Concept：related_to（章节提及知识点，不是种属包含）
 * - Concept → Concept：仅按本体/依赖表连边（contains / precedes / contrasts_with / related_to）
 */

const SKIP_SECTIONS = new Set([
  '详细展开',
  '结语',
  '课堂笔记补充',
  '复习清单',
  '延伸阅读',
  '参考与致谢',
  '周计划',
  '作业与自测',
  '考前速记',
  '代码模板',
  '演算示范（结构）',
  '错题复盘模板',
  '自测题框架',
  '定理使用清单',
  '典型题型拆解',
  '例题精讲结构',
  '知识点串联',
  '建模步骤',
  '单位与量级',
  '实验与理论对照',
  '延伸',
])

/** 按主题分包，避免「轮询调度」在数据结构笔记里抽出「调度」 */
const TERM_PACKS = {
  数据结构: [
    '线性表',
    '顺序表',
    '链表',
    '单链表',
    '双向链表',
    '循环链表',
    '指针',
    '头结点',
    '时间复杂度',
    '空间复杂度',
    '快慢指针',
    '哈希表',
    '二叉树',
    '图结构',
    '栈',
    '队列',
  ],
  操作系统: ['进程', '线程', '调度', 'FCFS', 'SJF', '时间片', '死锁'],
  高等数学: ['导数', '微分', '极限'],
  线性代数: ['矩阵', '特征值', '特征向量'],
  大学物理: ['牛顿定律', '受力分析', '电场', '电势', '高斯定律'],
  英语: ['词汇', '语法'],
  概率统计: ['贝叶斯', '先验', '后验', '随机变量'],
}

const ALL_DOMAIN_TERMS = uniqueFlat(Object.values(TERM_PACKS))

/** 易误匹配的短词：仅在明确数据结构语境下采纳 */
const AMBIGUOUS_TERMS = new Set(['图', '调度'])

function uniqueFlat(lists) {
  const seen = new Set()
  const out = []
  for (const list of lists) {
    for (const item of list) {
      if (seen.has(item)) continue
      seen.add(item)
      out.push(item)
    }
  }
  return out
}

function resolveDomainTerms(subject, topic) {
  const blob = `${subject || ''} ${topic || ''}`
  for (const [packName, terms] of Object.entries(TERM_PACKS)) {
    if (blob.includes(packName)) return terms
  }
  // 主题别名
  if (/链表|线性表|算法/.test(blob)) return TERM_PACKS.数据结构
  if (/进程|线程|死锁/.test(blob)) return TERM_PACKS.操作系统
  if (/贝叶斯|概率/.test(blob)) return TERM_PACKS.概率统计
  return ALL_DOMAIN_TERMS
}

/**
 * 概念种属：parent contains child（方向不可反）
 * 例：线性表 contains 链表；链表 contains 单链表
 */
const CONTAINS_ONTOLOGY = [
  ['线性表', '链表'],
  ['线性表', '顺序表'],
  ['链表', '单链表'],
  ['链表', '双向链表'],
  ['链表', '循环链表'],
  ['二叉树', '二叉搜索树'],
]

/**
 * 其它概念关系：[from, to, relation]
 * 刻意保持精简，避免知识点之间边过密
 */
const CONCEPT_RELATIONS = [
  ['指针', '链表', 'precedes'],
  ['头结点', '链表', 'related_to'],
  ['快慢指针', '链表', 'related_to'],
  ['快慢指针', '指针', 'depends_on'],
  ['顺序表', '链表', 'contrasts_with'],
  ['时间复杂度', '空间复杂度', 'contrasts_with'],
  ['进程', '调度', 'related_to'],
  ['导数', '微分', 'related_to'],
  ['矩阵', '特征值', 'derived_from'],
  ['电场', '电势', 'related_to'],
]

function slug(text) {
  return String(text || '')
    .trim()
    .toLowerCase()
    .replace(/\s+/g, '-')
    .replace(/[^\w\u4e00-\u9fff-]/g, '')
    .slice(0, 48)
}

function cleanTitle(title) {
  return String(title || '')
    .replace(/（#\d+）/g, '')
    .replace(/\(#\d+\)/g, '')
    .trim()
}

function stripMd(text) {
  return String(text || '')
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/`[^`]+`/g, ' ')
    .replace(/!\[[^\]]*]\([^)]*\)/g, ' ')
    .replace(/\[[^\]]*]\([^)]*\)/g, ' ')
    .replace(/[#>*_\-|]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

function parseSections(content) {
  const lines = String(content || '').split(/\r?\n/)
  const sections = []
  let current = null

  for (const line of lines) {
    const h2 = line.match(/^##\s+(.+)\s*$/)
    if (h2) {
      const title = h2[1].trim()
      if (SKIP_SECTIONS.has(title) || title.includes('详细展开')) {
        current = null
        continue
      }
      current = { title, body: [] }
      sections.push(current)
      continue
    }
    if (current) current.body.push(line)
  }

  return sections
    .map((s) => ({ title: s.title, body: s.body.join('\n').trim() }))
    .filter((s) => s.title && !/^结语/.test(s.title))
    .slice(0, 8)
}

function shortenConcept(raw, allowedTerms = ALL_DOMAIN_TERMS) {
  let t = stripMd(raw)
  t = t.replace(/^[（(]?[一二三四五六七八九十\d]+[)）、.．]\s*/, '')
  t = t.replace(/^(理解|掌握|能比较|能独立|学会|熟悉|了解|梳理|对比|总结)/, '')
  // 取顿号/逗号前的核心短语
  t = t.split(/[，,；;：:]/)[0].trim()
  const terms = extractDomainTerms(t, allowedTerms)
  if (terms.length) return terms[0]
  if (t.length > 16) t = t.slice(0, 16)
  return t
}

function extractBullets(text, allowedTerms = ALL_DOMAIN_TERMS) {
  const items = []
  const lines = String(text || '').split(/\r?\n/)
  for (const line of lines) {
    const m = line.match(/^\s*[-*+]\s+(.+)$/) || line.match(/^\s*\d+\.\s+(.+)$/)
    if (!m) continue
    // 优先抽术语，避免整句学习目标变成超长节点名
    const terms = extractDomainTerms(m[1], allowedTerms)
    if (terms.length) {
      items.push(...terms)
      continue
    }
    const t = shortenConcept(m[1], allowedTerms)
    if (!t || t.length < 2 || t.length > 10) continue
    if (/^(先|再|然后|建议|注意|必做|阅读|做完|理解|掌握|能|完成)/.test(t)) continue
    items.push(t)
  }
  return items
}

function isAmbiguousNoise(term, text) {
  if (!AMBIGUOUS_TERMS.has(term)) return false
  if (term === '图') {
    if (/如图|插图|示意图|图示|看图|下图|上图|左图|右图/.test(text) && !/图结构|图论|有向图|无向图/.test(text)) {
      return true
    }
    return !/图结构|图论|有向图|无向图|邻接/.test(text)
  }
  if (term === '调度') {
    // 「轮询调度」等复合词里的调度，不算操作系统知识点
    return /轮询调度|任务调度器/.test(text) && !/进程调度|CPU调度|调度算法|调度程序/.test(text)
  }
  return false
}

function hasStandaloneTerm(text, term) {
  return String(text || '').includes(term)
}

/**
 * 长词优先占用区间：
 * - 「单链表」会占住「链表」子串，避免重复抽短词
 * - 「理解线性表的…」仍能抽出「线性表」
 * - 跨主题误抽靠 TERM_PACKS + isAmbiguousNoise 拦截（如轮询调度→调度）
 */
function extractDomainTerms(text, allowedTerms = ALL_DOMAIN_TERMS) {
  const source = String(text || '')
  const sorted = [...allowedTerms].sort((a, b) => b.length - a.length)
  const found = []
  const occupied = []

  const overlaps = (start, end) => occupied.some(([s, e]) => !(end <= s || start >= e))

  for (const term of sorted) {
    if (isAmbiguousNoise(term, source)) continue
    let from = 0
    while (from <= source.length) {
      const idx = source.indexOf(term, from)
      if (idx < 0) break
      const end = idx + term.length
      if (!overlaps(idx, end)) {
        found.push(term)
        occupied.push([idx, end])
        break
      }
      from = end
    }
  }

  if (
    allowedTerms.includes('图结构') &&
    !found.includes('图结构') &&
    /(?:有向图|无向图|邻接矩阵|邻接表|图论)/.test(source)
  ) {
    found.push('图结构')
  }
  return found
}

function uniqueKeepOrder(list) {
  const seen = new Set()
  const out = []
  for (const item of list) {
    const key = String(item).trim()
    if (!key || seen.has(key)) continue
    seen.add(key)
    out.push(key)
  }
  return out
}

function addNode(nodes, map, node) {
  if (map.has(node.id)) return map.get(node.id)
  nodes.push(node)
  map.set(node.id, node)
  return node
}

function addLink(links, linkSet, source, target, relation) {
  if (!source || !target || source === target) return
  const key = `${source}->${target}:${relation}`
  if (linkSet.has(key)) return
  linkSet.add(key)
  links.push({
    id: `e-${links.length + 1}`,
    source,
    target,
    relation,
  })
}

function conceptId(name) {
  return `c-${slug(name)}`
}

function isCleanConceptName(name, allowedTerms = ALL_DOMAIN_TERMS) {
  const t = String(name || '').trim()
  if (!t) return false
  if (allowedTerms.includes(t)) return true
  if (t.length > 8) return false
  if (/\s/.test(t)) return false
  if (/[与及的了着在和或`'"“”<>]/.test(t)) return false
  if (/混淆|导致|不可|直接|处理|一次|多个/.test(t)) return false
  return true
}

/** 章节标题是否偏「学习活动」而非知识容器 */
function isActivitySection(title) {
  return /误区|练习|建议|追问|清单|目标|对比|复习|自测|作业/.test(String(title || ''))
}

/**
 * 写入概念本体边，并删除与本体冲突的错误 contains
 */
function applyConceptOntology(nodes, links, linkSet, nodeMap) {
  const conceptNames = new Set(
    nodes.filter((n) => n.label === 'Concept').map((n) => n.name),
  )

  // 删掉概念之间任意「非本体」contains，避免 链表 contains 线性表 这类反边
  const ontologyKeys = new Set(
    CONTAINS_ONTOLOGY.map(([p, c]) => `${conceptId(p)}->${conceptId(c)}:contains`),
  )

  for (let i = links.length - 1; i >= 0; i -= 1) {
    const link = links[i]
    const src = nodeMap.get(link.source)
    const tgt = nodeMap.get(link.target)
    if (!src || !tgt) continue
    if (src.label !== 'Concept' || tgt.label !== 'Concept') continue
    if (link.relation !== 'contains') continue
    const key = `${link.source}->${link.target}:contains`
    if (!ontologyKeys.has(key)) {
      links.splice(i, 1)
      linkSet.delete(key)
    }
  }

  for (const [parent, child] of CONTAINS_ONTOLOGY) {
    if (!conceptNames.has(parent) || !conceptNames.has(child)) continue
    // 去掉反方向 contains
    const reverseKey = `${conceptId(child)}->${conceptId(parent)}:contains`
    if (linkSet.has(reverseKey)) {
      const idx = links.findIndex(
        (l) => l.source === conceptId(child) && l.target === conceptId(parent) && l.relation === 'contains',
      )
      if (idx >= 0) links.splice(idx, 1)
      linkSet.delete(reverseKey)
    }
    addLink(links, linkSet, conceptId(parent), conceptId(child), 'contains')
  }

  for (const [from, to, relation] of CONCEPT_RELATIONS) {
    if (!conceptNames.has(from) || !conceptNames.has(to)) continue
    addLink(links, linkSet, conceptId(from), conceptId(to), relation)
  }
}

/**
 * @param {{
 *   noteId: string,
 *   title: string,
 *   summary?: string,
 *   content?: string,
 *   subject?: string,
 *   topic?: string,
 *   tags?: string[],
 * }} note
 */
export function buildGraphFromNote(note) {
  const nodes = []
  const links = []
  const nodeMap = new Map()
  const linkSet = new Set()

  const topic = (note.topic || '').trim() || '知识点'
  const subject = (note.subject || '').trim() || '学科'
  const title = cleanTitle(note.title)
  const allowedTerms = resolveDomainTerms(subject, topic)
  const tags = Array.isArray(note.tags)
    ? note.tags.filter((t) => t && (allowedTerms.includes(t) || extractDomainTerms(t, allowedTerms).length))
    : []
  const content = String(note.content || '')
  const plain = stripMd(content)

  const rootId = `graph-${slug(topic) || 'root'}`
  addNode(nodes, nodeMap, {
    id: rootId,
    name: topic,
    label: 'Graph',
    level: 0,
    desc: `${subject} / ${topic} · 以笔记《${title}》为来源`,
    noteId: note.noteId,
  })

  const sections = parseSections(content)
  const sectionIds = []
  /** conceptId → 已关联的 sectionId，避免同一知识点被多个章节重复 related */
  const conceptHome = new Map()

  // 先建齐章节节点（保持目录顺序）
  for (const section of sections) {
    const sid = `sec-${slug(section.title)}`
    addNode(nodes, nodeMap, {
      id: sid,
      name: section.title,
      label: 'Section',
      level: 1,
      desc: stripMd(section.body).slice(0, 80) || `来自笔记章节「${section.title}」`,
      noteId: note.noteId,
    })
    sectionIds.push(sid)
    addLink(links, linkSet, rootId, sid, 'contains')
  }

  // 抽概念时优先「知识章节」，再处理「学习目标/练习」等活动章节，避免目标页抢走核心概念归属
  const sectionsForConcepts = [...sections].sort((a, b) => {
    const aa = isActivitySection(a.title) ? 1 : 0
    const bb = isActivitySection(b.title) ? 1 : 0
    return aa - bb
  })

  for (const section of sectionsForConcepts) {
    const sid = `sec-${slug(section.title)}`
    const localConcepts = uniqueKeepOrder([
      ...extractBullets(section.body, allowedTerms).slice(0, 6),
      ...extractDomainTerms(section.body, allowedTerms).slice(0, 6),
    ]).slice(0, 8)

    for (const concept of localConcepts) {
      if (concept === topic) continue
      if (!isCleanConceptName(concept, allowedTerms)) continue
      const cid = conceptId(concept)
      addNode(nodes, nodeMap, {
        id: cid,
        name: concept,
        label: 'Concept',
        level: 2,
        desc: `知识点 · 出自「${section.title}」`,
        noteId: note.noteId,
      })
      // 章节「提及」知识点，不用 contains；每个概念只挂一个主章节
      if (!conceptHome.has(cid)) {
        conceptHome.set(cid, sid)
        addLink(links, linkSet, sid, cid, 'related_to')
      }
    }
  }

  // 标签与全文术语（仍限制在本主题术语表内）
  const globalConcepts = uniqueKeepOrder([
    ...tags,
    ...extractDomainTerms(plain, allowedTerms),
    ...extractBullets(content, allowedTerms).slice(0, 8),
  ]).slice(0, 10)

  for (const concept of globalConcepts) {
    if (!concept || concept === topic) continue
    if (!isCleanConceptName(concept, allowedTerms)) continue
    const cid = conceptId(concept)
    const existed = nodeMap.has(cid)
    addNode(nodes, nodeMap, {
      id: cid,
      name: concept,
      label: 'Concept',
      level: 2,
      desc: tags.includes(concept) ? '笔记标签' : '从正文提取的知识点',
      noteId: note.noteId,
    })
    if (existed || conceptHome.has(cid)) continue

    // 按章节正文出现次数打分，知识章节加权，避免挂错地方
    let prefer = rootId
    let bestScore = 0
    for (const section of sections) {
      const sid = `sec-${slug(section.title)}`
      const hits = section.body.split(concept).length - 1
      if (hits <= 0) continue
      let score = hits * 2
      if (!isActivitySection(section.title)) score += 3
      if (extractDomainTerms(section.body, allowedTerms).includes(concept)) score += 2
      if (score > bestScore) {
        bestScore = score
        prefer = sid
      }
    }

    conceptHome.set(cid, prefer)
    addLink(links, linkSet, prefer, cid, 'related_to')
  }

  // 若主题本身就是学科大类，把直接挂在主题下的一级概念用 related_to 即可（已处理）

  applyConceptOntology(nodes, links, linkSet, nodeMap)

  // 保证至少有若干概念节点
  if (nodes.filter((n) => n.label === 'Concept').length < 3) {
    const fallbacks = uniqueKeepOrder([
      title.replace(/[:：].*$/, '').trim(),
      ...tags,
      subject,
      '核心定义',
      '例题练习',
      '易错点',
    ]).slice(0, 6)
    for (const name of fallbacks) {
      if (!name || name === topic) continue
      const cid = conceptId(name)
      addNode(nodes, nodeMap, {
        id: cid,
        name,
        label: 'Concept',
        level: 2,
        desc: note.summary || '由笔记主题生成',
        noteId: note.noteId,
      })
      addLink(links, linkSet, rootId, cid, 'related_to')
    }
    applyConceptOntology(nodes, links, linkSet, nodeMap)
  }

  return {
    meta: {
      title: `${topic} · 知识点图谱`,
      description: `基于笔记《${title}》生成（参考 StudyAI KG：Graph / Section / Concept）`,
      subject,
      topic,
      noteId: note.noteId,
      noteTitle: title,
      tags,
      source: 'note-content',
    },
    nodes,
    links,
  }
}

/**
 * 合并同一细分主题下多篇笔记的图谱（去重概念）
 */
export function buildGraphFromNotes(notes, topicName) {
  if (!notes.length) {
    return {
      meta: {
        title: `${topicName || '主题'} · 知识点图谱`,
        description: '暂无可用笔记',
        subject: '',
        topic: topicName || '',
        noteId: null,
        noteTitle: '',
        tags: [],
        source: 'empty',
      },
      nodes: [],
      links: [],
    }
  }

  if (notes.length === 1) return buildGraphFromNote(notes[0])

  const graphs = notes.map((n) => buildGraphFromNote(n))
  const topic = topicName || notes[0].topic || '知识点'
  const subject = notes[0].subject || ''
  const rootId = `graph-${slug(topic) || 'root'}`

  const nodes = []
  const links = []
  const nodeMap = new Map()
  const linkSet = new Set()

  addNode(nodes, nodeMap, {
    id: rootId,
    name: topic,
    label: 'Graph',
    level: 0,
    desc: `${subject} / ${topic} · 合并 ${notes.length} 篇笔记`,
    noteId: null,
  })

  for (const g of graphs) {
    for (const n of g.nodes) {
      if (n.label === 'Graph') continue
      if (n.label === 'Section') {
        const noteShort = cleanTitle(g.meta.noteTitle).slice(0, 10)
        const sid = `${n.id}-${slug(g.meta.noteId || noteShort)}`
        addNode(nodes, nodeMap, {
          ...n,
          id: sid,
          name: n.name,
          desc: `${n.desc || ''}（${noteShort}）`.trim(),
        })
        addLink(links, linkSet, rootId, sid, 'contains')
        for (const l of g.links) {
          if (l.source !== n.id) continue
          const target = g.nodes.find((x) => x.id === l.target)
          if (!target) continue
          addNode(nodes, nodeMap, { ...target })
          // 保留原关系类型；旧 contains(章节→概念) 在单笔记构建里已改为 related_to
          addLink(links, linkSet, sid, target.id, l.relation === 'contains' ? 'related_to' : l.relation)
        }
        continue
      }
      if (n.label === 'Concept') {
        addNode(nodes, nodeMap, { ...n })
        addLink(links, linkSet, rootId, n.id, 'related_to')
      }
    }

    // 合并概念间本体边
    for (const l of g.links) {
      const src = g.nodes.find((x) => x.id === l.source)
      const tgt = g.nodes.find((x) => x.id === l.target)
      if (!src || !tgt) continue
      if (src.label !== 'Concept' || tgt.label !== 'Concept') continue
      addNode(nodes, nodeMap, { ...src })
      addNode(nodes, nodeMap, { ...tgt })
      addLink(links, linkSet, src.id, tgt.id, l.relation)
    }
  }

  applyConceptOntology(nodes, links, linkSet, nodeMap)

  return {
    meta: {
      title: `${topic} · 知识点图谱`,
      description: `合并「${topic}」下 ${notes.length} 篇笔记的知识点（StudyAI KG 层级）`,
      subject,
      topic,
      noteId: null,
      noteTitle: '',
      tags: uniqueKeepOrder(notes.flatMap((n) => n.tags || [])).slice(0, 12),
      source: 'topic-merge',
    },
    nodes,
    links,
  }
}
