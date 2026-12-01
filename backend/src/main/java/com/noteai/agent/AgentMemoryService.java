package com.noteai.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 智能体会话记忆：优先 Redis 存储最近 N 轮对话，Redis 不可用时降级为内存 Map。
 * 与项目现有 HotNoteRedisService 的容错风格保持一致。
 */
@Service
public class AgentMemoryService {
    private static final Logger log = LoggerFactory.getLogger(AgentMemoryService.class);
    private static final String KEY_PREFIX = "noteai:agent:chat:";
    /** 每个会话保留的最大消息条数（用户 + 助手合计） */
    private static final int MAX_MESSAGES = 10;

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper = new ObjectMapper();
    /** 内存兜底：sessionId -> 消息列表 */
    private final Map<String, List<Map<String, String>>> memoryFallback = new ConcurrentHashMap<>();

    public AgentMemoryService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 读取会话历史（按时间正序） */
    public List<Map<String, String>> history(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return Collections.emptyList();
        try {
            String raw = redis.opsForValue().get(KEY_PREFIX + sessionId);
            if (raw == null || raw.isBlank()) return Collections.emptyList();
            List<Map<String, String>> list = objectMapper.readValue(raw, new TypeReference<>() {});
            return list == null ? Collections.emptyList() : list;
        } catch (Exception e) {
            log.warn("Redis 读取会话记忆失败，使用内存兜底: {}", e.getMessage());
            return memoryFallback.getOrDefault(sessionId, Collections.emptyList());
        }
    }

    /** 记录一轮对话（用户消息 + 助手回复），自动截断到最近 MAX_MESSAGES 条 */
    public void record(String sessionId, String userMessage, String assistantReply) {
        if (sessionId == null || sessionId.isBlank()) return;
        List<Map<String, String>> history = new ArrayList<>(history(sessionId));
        history.add(Map.of("role", "user", "content", safe(userMessage)));
        history.add(Map.of("role", "assistant", "content", safe(assistantReply)));
        while (history.size() > MAX_MESSAGES) {
            history.remove(0);
        }
        persist(sessionId, history);
    }

    private void persist(String sessionId, List<Map<String, String>> history) {
        try {
            redis.opsForValue().set(KEY_PREFIX + sessionId, objectMapper.writeValueAsString(history));
            memoryFallback.remove(sessionId);
        } catch (Exception e) {
            log.warn("Redis 写入会话记忆失败，写入内存兜底: {}", e.getMessage());
            memoryFallback.put(sessionId, history);
        }
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    /** 构造一条历史消息结构（供 Prompt 编排使用） */
    public static Map<String, String> message(String role, String content) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content == null ? "" : content);
        return m;
    }
}
