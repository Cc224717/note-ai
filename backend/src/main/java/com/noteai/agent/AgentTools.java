package com.noteai.agent;

import com.noteai.agent.dto.AgentSourceRef;
import com.noteai.entity.Note;
import com.noteai.mapper.NoteMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 智能体可调用的数据工具（P1：检索增强 + 工具调用的本地封装）。
 * 目前采用"先检索再生成"的 RAG 编排；工具方法保持独立，后续可平滑替换为 Spring AI Function Calling。
 */
@Component
public class AgentTools {
    private static final Logger log = LoggerFactory.getLogger(AgentTools.class);
    private static final int DEFAULT_LIMIT = 5;

    private final NoteMapper noteMapper;

    public AgentTools(NoteMapper noteMapper) {
        this.noteMapper = noteMapper;
    }

    /**
     * 按用户问题在公开已发布笔记中检索。
     * 课设数据量小，采用内存侧二字词（bigram）匹配标题/摘要/主题/标签，避免整句 SQL LIKE 失配。
     */
    public List<Note> searchPublic(String message) {
        String msg = message == null ? "" : message.toLowerCase().trim();
        if (msg.isEmpty()) return List.of();
        try {
            Set<String> grams = bigrams(msg);
            if (grams.isEmpty()) return List.of();
            return noteMapper.findAllPublic().stream()
                    .map(n -> Map.entry(n, score(n, grams)))
                    .filter(e -> e.getValue() > 0)
                    .sorted(Comparator.<Map.Entry<Note, Integer>>comparingInt(Map.Entry::getValue).reversed())
                    .limit(DEFAULT_LIMIT)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("智能体检索笔记失败 message={}: {}", msg, e.getMessage());
            return List.of();
        }
    }

    private int score(Note n, Set<String> grams) {
        String tags = String.join(" ", noteMapper.findTags(n.getId()));
        String title = lower(n.getTitle());
        String fields = lower(title + " " + n.getSummary() + " " + n.getSubjectName() + " "
                + n.getTopicName() + " " + tags);
        int score = 0;
        for (String g : grams) {
            if (fields.contains(g)) {
                score += title.contains(g) ? 3 : 1;
            }
        }
        return score;
    }

    /** 提取中文/字母数字二元组，过滤纯符号片段 */
    private Set<String> bigrams(String text) {
        String cleaned = text.replaceAll("[^\\p{IsHan}a-z0-9]", " ");
        String[] parts = cleaned.split("\\s+");
        Set<String> grams = new java.util.HashSet<>();
        for (String p : parts) {
            if (p.length() < 2) continue;
            for (int i = 0; i < p.length() - 1; i++) {
                grams.add(p.substring(i, i + 2));
            }
        }
        return grams;
    }

    private String lower(String s) {
        return s == null ? "" : s.toLowerCase();
    }

    /** 取笔记详情（不限状态，用于当前浏览上下文；来源引用时再过滤） */
    public Note findById(String noteId) {
        if (noteId == null || noteId.isBlank()) return null;
        try {
            Note n = noteMapper.findById(noteId);
            // 仅公开已发布笔记，或当前登录用户本人/管理员可见的笔记，才能进入提示词
            return n != null && com.noteai.user.service.NoteService.canView(n, com.noteai.common.UserContext.get())
                    ? n : null;
        } catch (Exception e) {
            log.warn("智能体查询笔记详情失败 id={}: {}", noteId, e.getMessage());
            return null;
        }
    }

    /** 查找与某笔记同学科/主题的关联笔记 */
    public List<Note> relatedByNote(Note note) {
        if (note == null) return List.of();
        try {
            return noteMapper.findRelatedByCategory(note.getSubjectId(), note.getTopicId(), note.getId(), DEFAULT_LIMIT);
        } catch (Exception e) {
            log.warn("智能体查询关联笔记失败 id={}: {}", note.getId(), e.getMessage());
            return List.of();
        }
    }

    /** 组装回答引用来源，去重并截断 */
    public List<AgentSourceRef> toSources(List<Note> notes) {
        Map<String, AgentSourceRef> dedup = new LinkedHashMap<>();
        for (Note n : notes) {
            if (n == null || dedup.containsKey(n.getId())) continue;
            dedup.put(n.getId(), new AgentSourceRef(
                    n.getId(),
                    n.getTitle(),
                    n.getSubjectName(),
                    n.getTopicName(),
                    n.getSummary()));
        }
        return new ArrayList<>(dedup.values());
    }

    /** 安全读取笔记标签，异常时返回空列表 */
    public List<String> findTagsSafe(String noteId) {
        try {
            return noteMapper.findTags(noteId);
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 拼接给大模型的笔记资料片段（截断正文，控制 Prompt 长度） */
    public String renderNoteBrief(Note n, boolean withContent) {
        StringBuilder sb = new StringBuilder();
        sb.append("- 标题：").append(n.getTitle())
                .append("（").append(n.getSubjectName() == null ? "" : n.getSubjectName())
                .append(" / ").append(n.getTopicName() == null ? "" : n.getTopicName()).append("）");
        if (n.getSummary() != null && !n.getSummary().isBlank()) {
            sb.append("\n  摘要：").append(truncate(n.getSummary(), 120));
        }
        if (withContent && n.getContent() != null && !n.getContent().isBlank()) {
            sb.append("\n  正文：").append(truncate(n.getContent(), 600));
        }
        List<String> tags = noteMapper.findTags(n.getId());
        if (!tags.isEmpty()) {
            sb.append("\n  标签：").append(String.join("、", tags));
        }
        return sb.toString();
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }
}
