package com.noteai.user.service;

import com.noteai.common.BizException;
import com.noteai.entity.Category;
import com.noteai.entity.Note;
import com.noteai.mapper.CategoryMapper;
import com.noteai.mapper.NoteMapper;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从笔记 Markdown 构建知识点图谱（Graph / Section / Concept 三级结构）。
 */
@Service
public class NoteGraphService {

    private static final Set<String> SKIP_SECTIONS = Set.of(
            "详细展开", "结语", "课堂笔记补充", "复习清单", "延伸阅读", "参考与致谢",
            "周计划", "作业与自测", "考前速记", "代码模板", "演算示范（结构）",
            "错题复盘模板", "自测题框架", "定理使用清单", "典型题型拆解",
            "例题精讲结构", "知识点串联", "建模步骤", "单位与量级", "实验与理论对照", "延伸"
    );

    private static final Map<String, List<String>> TERM_PACKS = new LinkedHashMap<>();
    private static final List<String> ALL_DOMAIN_TERMS;
    private static final Set<String> AMBIGUOUS_TERMS = Set.of("图", "调度");

    private static final List<String[]> CONTAINS_ONTOLOGY = List.of(
            new String[]{"线性表", "链表"},
            new String[]{"线性表", "顺序表"},
            new String[]{"链表", "单链表"},
            new String[]{"链表", "双向链表"},
            new String[]{"链表", "循环链表"},
            new String[]{"二叉树", "二叉搜索树"}
    );

    private static final List<String[]> CONCEPT_RELATIONS = List.of(
            new String[]{"指针", "链表", "precedes"},
            new String[]{"头结点", "链表", "related_to"},
            new String[]{"快慢指针", "链表", "related_to"},
            new String[]{"快慢指针", "指针", "depends_on"},
            new String[]{"顺序表", "链表", "contrasts_with"},
            new String[]{"时间复杂度", "空间复杂度", "contrasts_with"},
            new String[]{"进程", "调度", "related_to"},
            new String[]{"导数", "微分", "related_to"},
            new String[]{"矩阵", "特征值", "derived_from"},
            new String[]{"电场", "电势", "related_to"}
    );

    private static final Pattern H2_PATTERN = Pattern.compile("^##\\s+(.+)\\s*$");
    private static final Pattern BULLET_PATTERN = Pattern.compile("^\\s*(?:[-*+]|\\d+\\.)\\s+(.+)$");
    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```[\\s\\S]*?```");
    private static final Pattern INLINE_CODE_PATTERN = Pattern.compile("`[^`]+`");
    private static final Pattern IMAGE_PATTERN = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern LINK_PATTERN = Pattern.compile("\\[[^\\]]*]\\([^)]*\\)");
    private static final Pattern ACTIVITY_SECTION_PATTERN = Pattern.compile("误区|练习|建议|追问|清单|目标|对比|复习|自测|作业");
    private static final Pattern BAD_CONCEPT_PREFIX = Pattern.compile("^(先|再|然后|建议|注意|必做|阅读|做完|理解|掌握|能|完成)");
    private static final Pattern BAD_CONCEPT_CHARS = Pattern.compile("[与及的了着在和或`'\"“”<>]");
    private static final Pattern BAD_CONCEPT_WORDS = Pattern.compile("混淆|导致|不可|直接|处理|一次|多个");
    private static final Pattern GRAPH_SYNONYM_PATTERN = Pattern.compile("有向图|无向图|邻接矩阵|邻接表|图论");
    private static final Pattern FIG_NOISE_PATTERN = Pattern.compile("如图|插图|示意图|图示|看图|下图|上图|左图|右图");
    private static final Pattern GRAPH_CTX_PATTERN = Pattern.compile("图结构|图论|有向图|无向图|邻接");
    private static final Pattern SCHED_NOISE_PATTERN = Pattern.compile("轮询调度|任务调度器");
    private static final Pattern SCHED_CTX_PATTERN = Pattern.compile("进程调度|CPU调度|调度算法|调度程序");

    static {
        TERM_PACKS.put("数据结构", List.of(
                "线性表", "顺序表", "链表", "单链表", "双向链表", "循环链表",
                "指针", "头结点", "时间复杂度", "空间复杂度", "快慢指针",
                "哈希表", "二叉树", "图结构", "栈", "队列"
        ));
        TERM_PACKS.put("操作系统", List.of("进程", "线程", "调度", "FCFS", "SJF", "时间片", "死锁"));
        TERM_PACKS.put("高等数学", List.of("导数", "微分", "极限"));
        TERM_PACKS.put("线性代数", List.of("矩阵", "特征值", "特征向量"));
        TERM_PACKS.put("大学物理", List.of("牛顿定律", "受力分析", "电场", "电势", "高斯定律"));
        TERM_PACKS.put("英语", List.of("词汇", "语法"));
        TERM_PACKS.put("概率统计", List.of("贝叶斯", "先验", "后验", "随机变量"));

        LinkedHashSet<String> all = new LinkedHashSet<>();
        for (List<String> list : TERM_PACKS.values()) {
            all.addAll(list);
        }
        ALL_DOMAIN_TERMS = List.copyOf(all);
    }

    private final NoteMapper noteMapper;
    private final CategoryMapper categoryMapper;

    public NoteGraphService(NoteMapper noteMapper, CategoryMapper categoryMapper) {
        this.noteMapper = noteMapper;
        this.categoryMapper = categoryMapper;
    }

    public List<Map<String, Object>> listNoteOptions() {
        List<Note> rows = noteMapper.findPublishedForGraph(200);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Note n : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", n.getId());
            item.put("title", n.getTitle());
            item.put("summary", n.getSummary());
            item.put("subject", n.getSubjectName());
            item.put("topic", n.getTopicName());
            item.put("subjectId", n.getSubjectId());
            item.put("topicId", n.getTopicId());
            item.put("updatedAt", n.getUpdatedAt());
            item.put("tags", noteMapper.findTags(n.getId()));
            out.add(item);
        }
        return out;
    }

    public Map<String, Object> buildByNoteId(String noteId) {
        Note note = noteMapper.findById(noteId);
        if (note == null || !"published".equals(note.getStatus())) {
            throw new BizException(404, "笔记不存在或未发布");
        }
        return buildGraphFromNote(note, noteMapper.findTags(note.getId()));
    }

    public Map<String, Object> buildByTopicId(String topicId) {
        Category topic = categoryMapper.findById(topicId);
        if (topic == null) {
            throw new BizException(404, "细分主题不存在");
        }
        List<Note> rows = noteMapper.findPublishedByTopicId(topicId, 12);
        if (rows.isEmpty()) {
            throw new BizException(400, "该主题下暂无已发布笔记");
        }
        return buildGraphFromNotes(rows, topic.getName());
    }

    public Map<String, Object> buildDefault() {
        List<Note> latest = noteMapper.findPublishedForGraph(1);
        if (latest.isEmpty()) {
            throw new BizException(400, "暂无已发布笔记，无法生成图谱");
        }
        Note n = latest.get(0);
        return buildGraphFromNote(n, noteMapper.findTags(n.getId()));
    }

    private Map<String, Object> buildGraphFromNote(Note note, List<String> rawTags) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        List<Map<String, Object>> links = new ArrayList<>();
        Map<String, Map<String, Object>> nodeMap = new LinkedHashMap<>();
        Set<String> linkSet = new HashSet<>();

        String topic = safeTrim(note.getTopicName(), "知识点");
        String subject = safeTrim(note.getSubjectName(), "学科");
        String title = cleanTitle(note.getTitle());
        List<String> allowedTerms = resolveDomainTerms(subject, topic);
        List<String> tags = new ArrayList<>();
        if (rawTags != null) {
            for (String t : rawTags) {
                if (t != null && !t.isBlank()
                        && (allowedTerms.contains(t) || !extractDomainTerms(t, allowedTerms).isEmpty())) {
                    tags.add(t);
                }
            }
        }
        String content = note.getContent() == null ? "" : note.getContent();
        String plain = stripMd(content);

        String rootId = "graph-" + (slug(topic).isEmpty() ? "root" : slug(topic));
        addNode(nodes, nodeMap, makeNode(
                rootId, topic, "Graph", 0,
                subject + " / " + topic + " · 以笔记《" + title + "》为来源",
                note.getId()
        ));

        List<Section> sections = parseSections(content);
        Map<String, String> conceptHome = new HashMap<>();

        for (Section section : sections) {
            String sid = "sec-" + slug(section.title);
            String desc = stripMd(section.body);
            if (desc.length() > 80) desc = desc.substring(0, 80);
            if (desc.isEmpty()) desc = "来自笔记章节「" + section.title + "」";
            addNode(nodes, nodeMap, makeNode(sid, section.title, "Section", 1, desc, note.getId()));
            addLink(links, linkSet, rootId, sid, "contains");
        }

        List<Section> sectionsForConcepts = new ArrayList<>(sections);
        sectionsForConcepts.sort(Comparator.comparingInt(s -> isActivitySection(s.title) ? 1 : 0));

        for (Section section : sectionsForConcepts) {
            String sid = "sec-" + slug(section.title);
            List<String> merged = new ArrayList<>();
            merged.addAll(limit(extractBullets(section.body, allowedTerms), 6));
            merged.addAll(limit(extractDomainTerms(section.body, allowedTerms), 6));
            List<String> localConcepts = limit(uniqueKeepOrder(merged), 8);

            for (String concept : localConcepts) {
                if (concept.equals(topic) || !isCleanConceptName(concept, allowedTerms)) continue;
                String cid = conceptId(concept);
                addNode(nodes, nodeMap, makeNode(
                        cid, concept, "Concept", 2,
                        "知识点 · 出自「" + section.title + "」",
                        note.getId()
                ));
                if (!conceptHome.containsKey(cid)) {
                    conceptHome.put(cid, sid);
                    addLink(links, linkSet, sid, cid, "related_to");
                }
            }
        }

        List<String> globalRaw = new ArrayList<>(tags);
        globalRaw.addAll(extractDomainTerms(plain, allowedTerms));
        globalRaw.addAll(limit(extractBullets(content, allowedTerms), 8));
        List<String> globalConcepts = limit(uniqueKeepOrder(globalRaw), 10);

        for (String concept : globalConcepts) {
            if (concept.isEmpty() || concept.equals(topic) || !isCleanConceptName(concept, allowedTerms)) continue;
            String cid = conceptId(concept);
            boolean existed = nodeMap.containsKey(cid);
            addNode(nodes, nodeMap, makeNode(
                    cid, concept, "Concept", 2,
                    tags.contains(concept) ? "笔记标签" : "从正文提取的知识点",
                    note.getId()
            ));
            if (existed || conceptHome.containsKey(cid)) continue;

            String prefer = rootId;
            int bestScore = 0;
            for (Section section : sections) {
                String sid = "sec-" + slug(section.title);
                int hits = countOccurrences(section.body, concept);
                if (hits <= 0) continue;
                int score = hits * 2;
                if (!isActivitySection(section.title)) score += 3;
                if (extractDomainTerms(section.body, allowedTerms).contains(concept)) score += 2;
                if (score > bestScore) {
                    bestScore = score;
                    prefer = sid;
                }
            }
            conceptHome.put(cid, prefer);
            addLink(links, linkSet, prefer, cid, "related_to");
        }

        applyConceptOntology(nodes, links, linkSet, nodeMap);

        long conceptCount = nodes.stream().filter(n -> "Concept".equals(n.get("label"))).count();
        if (conceptCount < 3) {
            List<String> fbRaw = new ArrayList<>();
            fbRaw.add(title.replaceAll("[:：].*$", "").trim());
            fbRaw.addAll(tags);
            fbRaw.add(subject);
            fbRaw.add("核心定义");
            fbRaw.add("例题练习");
            fbRaw.add("易错点");
            for (String name : limit(uniqueKeepOrder(fbRaw), 6)) {
                if (name.isEmpty() || name.equals(topic)) continue;
                String cid = conceptId(name);
                String desc = (note.getSummary() != null && !note.getSummary().isBlank())
                        ? note.getSummary() : "由笔记主题生成";
                addNode(nodes, nodeMap, makeNode(cid, name, "Concept", 2, desc, note.getId()));
                addLink(links, linkSet, rootId, cid, "related_to");
            }
            applyConceptOntology(nodes, links, linkSet, nodeMap);
        }

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("title", topic + " · 知识点图谱");
        meta.put("description", "基于笔记《" + title + "》生成（Graph / Section / Concept）");
        meta.put("subject", subject);
        meta.put("topic", topic);
        meta.put("noteId", note.getId());
        meta.put("noteTitle", title);
        meta.put("tags", tags);
        meta.put("source", "note-content");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("meta", meta);
        result.put("nodes", nodes);
        result.put("links", links);
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buildGraphFromNotes(List<Note> notes, String topicName) {
        if (notes.size() == 1) {
            Note single = notes.get(0);
            return buildGraphFromNote(single, noteMapper.findTags(single.getId()));
        }

        List<Map<String, Object>> graphs = new ArrayList<>();
        List<String> allTags = new ArrayList<>();
        for (Note n : notes) {
            List<String> t = noteMapper.findTags(n.getId());
            allTags.addAll(t);
            graphs.add(buildGraphFromNote(n, t));
        }

        String topic = safeTrim(topicName, safeTrim(notes.get(0).getTopicName(), "知识点"));
        String subject = safeTrim(notes.get(0).getSubjectName(), "");
        String rootId = "graph-" + (slug(topic).isEmpty() ? "root" : slug(topic));

        List<Map<String, Object>> nodes = new ArrayList<>();
        List<Map<String, Object>> links = new ArrayList<>();
        Map<String, Map<String, Object>> nodeMap = new LinkedHashMap<>();
        Set<String> linkSet = new HashSet<>();

        addNode(nodes, nodeMap, makeNode(
                rootId, topic, "Graph", 0,
                subject + " / " + topic + " · 合并 " + notes.size() + " 篇笔记",
                null
        ));

        for (Map<String, Object> g : graphs) {
            Map<String, Object> gMeta = (Map<String, Object>) g.get("meta");
            List<Map<String, Object>> gNodes = (List<Map<String, Object>>) g.get("nodes");
            List<Map<String, Object>> gLinks = (List<Map<String, Object>>) g.get("links");
            Map<String, Map<String, Object>> gNodeById = new HashMap<>();
            for (Map<String, Object> gn : gNodes) {
                gNodeById.put(String.valueOf(gn.get("id")), gn);
            }

            String noteTitle = String.valueOf(gMeta.getOrDefault("noteTitle", ""));
            String cleanedTitle = cleanTitle(noteTitle);
            String noteShort = cleanedTitle.length() > 10 ? cleanedTitle.substring(0, 10) : cleanedTitle;
            String gNoteId = gMeta.get("noteId") == null ? noteShort : String.valueOf(gMeta.get("noteId"));

            for (Map<String, Object> n : gNodes) {
                String label = String.valueOf(n.get("label"));
                if ("Graph".equals(label)) continue;
                if ("Section".equals(label)) {
                    String origId = String.valueOf(n.get("id"));
                    String sid = origId + "-" + slug(gNoteId);
                    Map<String, Object> copy = new LinkedHashMap<>(n);
                    copy.put("id", sid);
                    String desc = String.valueOf(n.getOrDefault("desc", ""));
                    copy.put("desc", (desc + "（" + noteShort + "）").trim());
                    addNode(nodes, nodeMap, copy);
                    addLink(links, linkSet, rootId, sid, "contains");

                    for (Map<String, Object> l : gLinks) {
                        if (!origId.equals(l.get("source"))) continue;
                        Map<String, Object> target = gNodeById.get(String.valueOf(l.get("target")));
                        if (target == null) continue;
                        addNode(nodes, nodeMap, new LinkedHashMap<>(target));
                        String rel = String.valueOf(l.get("relation"));
                        addLink(links, linkSet, sid, String.valueOf(target.get("id")),
                                "contains".equals(rel) ? "related_to" : rel);
                    }
                    continue;
                }
                if ("Concept".equals(label)) {
                    addNode(nodes, nodeMap, new LinkedHashMap<>(n));
                    addLink(links, linkSet, rootId, String.valueOf(n.get("id")), "related_to");
                }
            }

            for (Map<String, Object> l : gLinks) {
                Map<String, Object> src = gNodeById.get(String.valueOf(l.get("source")));
                Map<String, Object> tgt = gNodeById.get(String.valueOf(l.get("target")));
                if (src == null || tgt == null) continue;
                if (!"Concept".equals(src.get("label")) || !"Concept".equals(tgt.get("label"))) continue;
                addNode(nodes, nodeMap, new LinkedHashMap<>(src));
                addNode(nodes, nodeMap, new LinkedHashMap<>(tgt));
                addLink(links, linkSet, String.valueOf(src.get("id")),
                        String.valueOf(tgt.get("id")), String.valueOf(l.get("relation")));
            }
        }

        applyConceptOntology(nodes, links, linkSet, nodeMap);

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("title", topic + " · 知识点图谱");
        meta.put("description", "合并「" + topic + "」下 " + notes.size() + " 篇笔记的知识点");
        meta.put("subject", subject);
        meta.put("topic", topic);
        meta.put("noteId", null);
        meta.put("noteTitle", "");
        meta.put("tags", limit(uniqueKeepOrder(allTags), 12));
        meta.put("source", "topic-merge");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("meta", meta);
        result.put("nodes", nodes);
        result.put("links", links);
        return result;
    }

    private void applyConceptOntology(
            List<Map<String, Object>> nodes,
            List<Map<String, Object>> links,
            Set<String> linkSet,
            Map<String, Map<String, Object>> nodeMap
    ) {
        Set<String> conceptNames = new HashSet<>();
        for (Map<String, Object> n : nodes) {
            if ("Concept".equals(n.get("label"))) {
                conceptNames.add(String.valueOf(n.get("name")));
            }
        }

        Set<String> ontologyKeys = new HashSet<>();
        for (String[] pair : CONTAINS_ONTOLOGY) {
            ontologyKeys.add(conceptId(pair[0]) + "->" + conceptId(pair[1]) + ":contains");
        }

        for (int i = links.size() - 1; i >= 0; i--) {
            Map<String, Object> link = links.get(i);
            Map<String, Object> src = nodeMap.get(String.valueOf(link.get("source")));
            Map<String, Object> tgt = nodeMap.get(String.valueOf(link.get("target")));
            if (src == null || tgt == null) continue;
            if (!"Concept".equals(src.get("label")) || !"Concept".equals(tgt.get("label"))) continue;
            if (!"contains".equals(link.get("relation"))) continue;
            String key = link.get("source") + "->" + link.get("target") + ":contains";
            if (!ontologyKeys.contains(key)) {
                links.remove(i);
                linkSet.remove(key);
            }
        }

        for (String[] pair : CONTAINS_ONTOLOGY) {
            String parent = pair[0];
            String child = pair[1];
            if (!conceptNames.contains(parent) || !conceptNames.contains(child)) continue;
            String reverseKey = conceptId(child) + "->" + conceptId(parent) + ":contains";
            if (linkSet.contains(reverseKey)) {
                links.removeIf(l -> conceptId(child).equals(l.get("source"))
                        && conceptId(parent).equals(l.get("target"))
                        && "contains".equals(l.get("relation")));
                linkSet.remove(reverseKey);
            }
            addLink(links, linkSet, conceptId(parent), conceptId(child), "contains");
        }

        for (String[] rel : CONCEPT_RELATIONS) {
            if (!conceptNames.contains(rel[0]) || !conceptNames.contains(rel[1])) continue;
            addLink(links, linkSet, conceptId(rel[0]), conceptId(rel[1]), rel[2]);
        }
    }

    private List<String> resolveDomainTerms(String subject, String topic) {
        String blob = subject + " " + topic;
        for (Map.Entry<String, List<String>> entry : TERM_PACKS.entrySet()) {
            if (blob.contains(entry.getKey())) return entry.getValue();
        }
        if (Pattern.compile("链表|线性表|算法").matcher(blob).find()) return TERM_PACKS.get("数据结构");
        if (Pattern.compile("进程|线程|死锁").matcher(blob).find()) return TERM_PACKS.get("操作系统");
        if (Pattern.compile("贝叶斯|概率").matcher(blob).find()) return TERM_PACKS.get("概率统计");
        return ALL_DOMAIN_TERMS;
    }

    private List<Section> parseSections(String content) {
        List<Section> sections = new ArrayList<>();
        Section current = null;
        for (String line : content.split("\\r?\\n")) {
            Matcher m = H2_PATTERN.matcher(line);
            if (m.matches()) {
                String title = m.group(1).trim();
                if (SKIP_SECTIONS.contains(title) || title.contains("详细展开")) {
                    current = null;
                    continue;
                }
                current = new Section(title);
                sections.add(current);
                continue;
            }
            if (current != null) current.lines.add(line);
        }
        List<Section> out = new ArrayList<>();
        for (Section s : sections) {
            if (s.title.isEmpty() || s.title.startsWith("结语")) continue;
            s.body = String.join("\n", s.lines).trim();
            out.add(s);
            if (out.size() >= 8) break;
        }
        return out;
    }

    private List<String> extractBullets(String text, List<String> allowedTerms) {
        List<String> items = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            Matcher m = BULLET_PATTERN.matcher(line);
            if (!m.matches()) continue;
            String raw = m.group(1);
            List<String> terms = extractDomainTerms(raw, allowedTerms);
            if (!terms.isEmpty()) {
                items.addAll(terms);
                continue;
            }
            String t = shortenConcept(raw, allowedTerms);
            if (t.length() < 2 || t.length() > 10) continue;
            if (BAD_CONCEPT_PREFIX.matcher(t).find()) continue;
            items.add(t);
        }
        return items;
    }

    private String shortenConcept(String raw, List<String> allowedTerms) {
        String t = stripMd(raw);
        t = t.replaceFirst("^[（(]?[一二三四五六七八九十\\d]+[)）、.．]\\s*", "");
        t = t.replaceFirst("^(理解|掌握|能比较|能独立|学会|熟悉|了解|梳理|对比|总结)", "");
        t = t.split("[，,；;：:]")[0].trim();
        List<String> terms = extractDomainTerms(t, allowedTerms);
        if (!terms.isEmpty()) return terms.get(0);
        return t.length() > 16 ? t.substring(0, 16) : t;
    }

    private boolean isAmbiguousNoise(String term, String text) {
        if (!AMBIGUOUS_TERMS.contains(term)) return false;
        if ("图".equals(term)) {
            if (FIG_NOISE_PATTERN.matcher(text).find() && !GRAPH_CTX_PATTERN.matcher(text).find()) {
                return true;
            }
            return !GRAPH_CTX_PATTERN.matcher(text).find();
        }
        if ("调度".equals(term)) {
            return SCHED_NOISE_PATTERN.matcher(text).find() && !SCHED_CTX_PATTERN.matcher(text).find();
        }
        return false;
    }

    private List<String> extractDomainTerms(String text, List<String> allowedTerms) {
        String source = text == null ? "" : text;
        List<String> sorted = new ArrayList<>(allowedTerms);
        sorted.sort((a, b) -> Integer.compare(b.length(), a.length()));

        List<String> found = new ArrayList<>();
        List<int[]> occupied = new ArrayList<>();

        for (String term : sorted) {
            if (isAmbiguousNoise(term, source)) continue;
            int from = 0;
            while (from <= source.length()) {
                int idx = source.indexOf(term, from);
                if (idx < 0) break;
                int end = idx + term.length();
                boolean overlap = false;
                for (int[] range : occupied) {
                    if (!(end <= range[0] || idx >= range[1])) {
                        overlap = true;
                        break;
                    }
                }
                if (!overlap) {
                    found.add(term);
                    occupied.add(new int[]{idx, end});
                    break;
                }
                from = end;
            }
        }

        if (allowedTerms.contains("图结构")
                && !found.contains("图结构")
                && GRAPH_SYNONYM_PATTERN.matcher(source).find()) {
            found.add("图结构");
        }
        return found;
    }

    private boolean isCleanConceptName(String name, List<String> allowedTerms) {
        String t = name == null ? "" : name.trim();
        if (t.isEmpty()) return false;
        if (allowedTerms.contains(t)) return true;
        if (t.length() > 8) return false;
        if (t.matches(".*\\s+.*")) return false;
        if (BAD_CONCEPT_CHARS.matcher(t).find()) return false;
        return !BAD_CONCEPT_WORDS.matcher(t).find();
    }

    private boolean isActivitySection(String title) {
        return title != null && ACTIVITY_SECTION_PATTERN.matcher(title).find();
    }

    private String stripMd(String text) {
        if (text == null) return "";
        String s = CODE_BLOCK_PATTERN.matcher(text).replaceAll(" ");
        s = INLINE_CODE_PATTERN.matcher(s).replaceAll(" ");
        s = IMAGE_PATTERN.matcher(s).replaceAll(" ");
        s = LINK_PATTERN.matcher(s).replaceAll(" ");
        s = s.replaceAll("[#>*_\\-|]", " ");
        return s.replaceAll("\\s+", " ").trim();
    }

    private String cleanTitle(String title) {
        if (title == null) return "";
        return title.replaceAll("（#\\d+）", "").replaceAll("\\(#\\d+\\)", "").trim();
    }

    private String slug(String text) {
        if (text == null) return "";
        String s = text.trim().toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "-")
                .replaceAll("[^\\w\\u4e00-\\u9fff-]", "");
        return s.length() > 48 ? s.substring(0, 48) : s;
    }

    private String conceptId(String name) {
        return "c-" + slug(name);
    }

    private Map<String, Object> makeNode(String id, String name, String label, int level, String desc, String noteId) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("id", id);
        node.put("name", name);
        node.put("label", label);
        node.put("level", level);
        node.put("desc", desc);
        node.put("noteId", noteId);
        return node;
    }

    private void addNode(List<Map<String, Object>> nodes, Map<String, Map<String, Object>> map, Map<String, Object> node) {
        String id = String.valueOf(node.get("id"));
        if (map.containsKey(id)) return;
        nodes.add(node);
        map.put(id, node);
    }

    private void addLink(List<Map<String, Object>> links, Set<String> linkSet, String source, String target, String relation) {
        if (source == null || target == null || source.isEmpty() || target.isEmpty() || source.equals(target)) return;
        String key = source + "->" + target + ":" + relation;
        if (linkSet.contains(key)) return;
        linkSet.add(key);
        Map<String, Object> link = new LinkedHashMap<>();
        link.put("id", "e-" + (links.size() + 1));
        link.put("source", source);
        link.put("target", target);
        link.put("relation", relation);
        links.add(link);
    }

    private List<String> uniqueKeepOrder(List<String> list) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String item : list) {
            if (item == null) continue;
            String k = item.trim();
            if (!k.isEmpty()) set.add(k);
        }
        return new ArrayList<>(set);
    }

    private List<String> limit(List<String> list, int max) {
        return list.size() <= max ? list : list.subList(0, max);
    }

    private int countOccurrences(String text, String sub) {
        if (text == null || sub == null || sub.isEmpty()) return 0;
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(sub, idx)) >= 0) {
            count++;
            idx += sub.length();
        }
        return count;
    }

    private String safeTrim(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) return fallback;
        return value.trim();
    }

    private static class Section {
        final String title;
        final List<String> lines = new ArrayList<>();
        String body = "";

        Section(String title) {
            this.title = title;
        }
    }
}
