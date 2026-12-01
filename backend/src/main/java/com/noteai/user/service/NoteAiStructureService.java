package com.noteai.user.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Spring AI 业务能力：根据笔记正文生成结构化摘要、推荐标签、知识要点
 * （不是通用聊天问答）
 */
@Service
public class NoteAiStructureService {
    private static final Logger log = LoggerFactory.getLogger(NoteAiStructureService.class);

    private final ObjectProvider<ChatModel> chatModelProvider;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public NoteAiStructureService(ObjectProvider<ChatModel> chatModelProvider) {
        this.chatModelProvider = chatModelProvider;
    }

    public Map<String, Object> structureNote(String title, String subject, String topic, String content) {
        ChatModel model = chatModelProvider.getIfAvailable();
        if (model == null) {
            log.warn("ChatModel 不可用，使用本地规则降级");
            return fallback(title, subject, topic, content);
        }
        try {
            String prompt = """
                    你是笔记结构化助手。请阅读下面的课程笔记，输出严格 JSON（不要 Markdown 代码块），字段：
                    {
                      "summary": "80字以内中文摘要",
                      "tags": ["标签1","标签2","标签3"],
                      "keyPoints": ["要点1","要点2","要点3"],
                      "graphHints": [{"from":"概念A","to":"概念B","relation":"包含/对比/推导"}]
                    }
                    要求：贴合学科与主题；标签 3~6 个；要点 3~5 条；关系提示 1~3 条。

                    标题：%s
                    学科：%s
                    主题：%s
                    正文：
                    %s
                    """.formatted(
                    nullToEmpty(title),
                    nullToEmpty(subject),
                    nullToEmpty(topic),
                    truncate(nullToEmpty(content), 3500)
            );

            String raw = ChatClient.create(model)
                    .prompt()
                    .system("你只输出合法 JSON，不输出其他文字。")
                    .user(prompt)
                    .call()
                    .content();

            log.info("Spring AI 结构化完成 title={} rawLen={}", title, raw == null ? 0 : raw.length());
            return parseOrFallback(raw, title, subject, topic, content);
        } catch (Exception e) {
            log.error("Spring AI 调用失败，降级本地规则: {}", e.getMessage());
            return fallback(title, subject, topic, content);
        }
    }

    private Map<String, Object> parseOrFallback(String raw, String title, String subject, String topic, String content) {
        try {
            String json = extractJson(raw);
            JsonNode node = objectMapper.readTree(json);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("summary", textOr(node.path("summary").asText(), buildSummary(title, content)));
            result.put("tags", readStringList(node.get("tags")));
            result.put("keyPoints", readStringList(node.get("keyPoints")));
            result.put("graphHints", readGraph(node.get("graphHints")));
            result.put("source", "spring-ai");
            return result;
        } catch (Exception e) {
            log.warn("AI JSON 解析失败: {}", e.getMessage());
            return fallback(title, subject, topic, content);
        }
    }

    private Map<String, Object> fallback(String title, String subject, String topic, String content) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", buildSummary(title, content));
        List<String> tags = new ArrayList<>();
        if (notBlank(subject)) tags.add(subject);
        if (notBlank(topic)) tags.add(topic);
        tags.add("知识点");
        result.put("tags", tags);
        result.put("keyPoints", List.of(
                "抓住「" + (notBlank(topic) ? topic : title) + "」的核心定义",
                "结合例题或案例巩固理解",
                "整理可迁移的方法要点"
        ));
        result.put("graphHints", List.of(
                Map.of("from", notBlank(subject) ? subject : "学科",
                        "to", notBlank(topic) ? topic : "主题",
                        "relation", "包含")
        ));
        result.put("source", "fallback");
        return result;
    }

    private String buildSummary(String title, String content) {
        String text = (content == null ? "" : content)
                .replaceAll("[#>*`_\\-\\[\\]()]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (text.isEmpty()) text = nullToEmpty(title);
        if (text.length() > 80) text = text.substring(0, 80);
        return text;
    }

    private List<String> readStringList(JsonNode arr) {
        List<String> list = new ArrayList<>();
        if (arr == null || !arr.isArray()) return list;
        for (JsonNode n : arr) {
            String s = n.asText("").trim();
            if (!s.isEmpty()) list.add(s);
        }
        return list;
    }

    private List<Map<String, String>> readGraph(JsonNode arr) {
        List<Map<String, String>> list = new ArrayList<>();
        if (arr == null || !arr.isArray()) return list;
        for (JsonNode n : arr) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("from", n.path("from").asText(""));
            m.put("to", n.path("to").asText(""));
            m.put("relation", n.path("relation").asText("关联"));
            list.add(m);
        }
        return list;
    }

    private String extractJson(String raw) {
        if (raw == null) return "{}";
        String s = raw.trim();
        if (s.startsWith("```")) {
            int start = s.indexOf('{');
            int end = s.lastIndexOf('}');
            if (start >= 0 && end > start) return s.substring(start, end + 1);
        }
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) return s.substring(start, end + 1);
        return s;
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private String textOr(String a, String b) {
        return notBlank(a) ? a.trim() : b;
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
