package com.noteai.agent;

import com.noteai.agent.dto.AgentChatRequest;
import com.noteai.agent.dto.AgentChatResponse;
import com.noteai.agent.dto.AgentSourceRef;
import com.noteai.entity.Note;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 笔记智能体编排：会话记忆 + 笔记/图谱数据检索（RAG）+ 大模型生成 + 本地规则降级。
 * 支持普通问答、复习提纲、练习题三种模式；回答可 SSE 流式推送。
 */
@Service
public class AgentService {
    private static final Logger log = LoggerFactory.getLogger(AgentService.class);
    private static final long SSE_TIMEOUT = 120_000L;

    private final AgentTools tools;
    private final AgentMemoryService memory;
    private final ObjectProvider<ChatModel> chatModelProvider;

    public AgentService(AgentTools tools,
                        AgentMemoryService memory,
                        ObjectProvider<ChatModel> chatModelProvider) {
        this.tools = tools;
        this.memory = memory;
        this.chatModelProvider = chatModelProvider;
    }

    /** 非流式对话（保留兼容） */
    public AgentChatResponse chat(AgentChatRequest request) {
        Prepared prepared = prepare(request);
        String mode = resolveMode(request.getMode(), prepared.rawMessage);

        String reply;
        String source;
        ChatModel model = chatModelProvider.getIfAvailable();
        if (model != null) {
            try {
                String[] systemAndUser = buildPrompt(mode, prepared);
                reply = ChatClient.create(model)
                        .prompt()
                        .system(systemAndUser[0])
                        .user(systemAndUser[1])
                        .call()
                        .content();
                source = "spring-ai";
            } catch (Exception e) {
                log.error("智能体大模型调用失败，降级本地规则: {}", e.getMessage());
                reply = fallbackText(mode, prepared);
                source = "fallback";
            }
        } else {
            log.warn("ChatModel 不可用，智能体使用本地规则降级");
            reply = fallbackText(mode, prepared);
            source = "fallback";
        }

        memory.record(prepared.sessionId, prepared.rawMessage, reply);
        return new AgentChatResponse(reply, prepared.sources, prepared.sessionId, source);
    }

    /** 流式对话：通过 SSE 逐段推送回答 */
    public SseEmitter streamChat(AgentChatRequest request) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        Prepared prepared = prepare(request);
        String mode = resolveMode(request.getMode(), prepared.rawMessage);
        ChatModel model = chatModelProvider.getIfAvailable();

        // 首条 meta 事件回传来源、会话与模式，供前端渲染
        sendEvent(emitter, "meta", Map.of(
                "sources", prepared.sources,
                "sessionId", prepared.sessionId,
                "mode", mode));

        StringBuilder accumulated = new StringBuilder();
        boolean[] usedFallback = {false};

        Runnable onComplete = () -> {
            memory.record(prepared.sessionId, prepared.rawMessage, accumulated.toString());
            sendEvent(emitter, "done", Map.of("sessionId", prepared.sessionId));
            emitter.complete();
        };

        if (model == null) {
            log.warn("ChatModel 不可用，流式降级本地规则");
            streamFallback(emitter, prepared, mode, accumulated, onComplete);
            return emitter;
        }

        try {
            String[] systemAndUser = buildPrompt(mode, prepared);
            Flux<String> flux = ChatClient.create(model)
                    .prompt()
                    .system(systemAndUser[0])
                    .user(systemAndUser[1])
                    .stream()
                    .content();

            flux.subscribe(
                    delta -> {
                        if (delta == null) return;
                        accumulated.append(delta);
                        sendDelta(emitter, delta, prepared, "spring-ai");
                    },
                    err -> {
                        log.error("流式大模型调用失败，降级本地规则: {}", err.getMessage());
                        if (!usedFallback[0]) {
                            usedFallback[0] = true;
                            streamFallback(emitter, prepared, mode, accumulated, onComplete);
                        }
                    },
                    onComplete
            );
        } catch (Exception e) {
            log.error("流式初始化失败，降级本地规则: {}", e.getMessage());
            streamFallback(emitter, prepared, mode, accumulated, onComplete);
        }
        return emitter;
    }

    // ---------- 上下文准备 ----------

    private Prepared prepare(AgentChatRequest request) {
        String message = request.getMessage() == null ? "" : request.getMessage().trim();
        String sessionId = (request.getSessionId() == null || request.getSessionId().isBlank())
                ? UUID.randomUUID().toString().replace("-", "").substring(0, 16)
                : request.getSessionId().trim();

        Note current = tools.findById(request.getNoteId());
        List<Note> keywordHits = tools.searchPublic(message);
        List<Note> related = current == null ? List.of() : tools.relatedByNote(current);

        Map<String, Note> candidates = new LinkedHashMap<>();
        if (current != null) candidates.put(current.getId(), current);
        for (Note n : keywordHits) candidates.putIfAbsent(n.getId(), n);
        for (Note n : related) candidates.putIfAbsent(n.getId(), n);
        List<Note> candidateList = new ArrayList<>(candidates.values());

        return new Prepared(sessionId, message, current, candidateList,
                tools.toSources(candidateList), memory.history(sessionId));
    }

    /** 模式识别：outline 提纲 / quiz 练习题 / chat 问答 */
    private String resolveMode(String mode, String message) {
        if (mode != null && !mode.isBlank()) {
            String m = mode.trim().toLowerCase();
            if (List.of("outline", "quiz", "chat").contains(m)) return m;
        }
        String msg = message == null ? "" : message;
        if (msg.contains("提纲") || msg.contains("大纲") || msg.contains("框架") || msg.contains("复习计划")) {
            return "outline";
        }
        if (msg.contains("题") || msg.contains("练习") || msg.contains("测验") || msg.contains("自测") || msg.contains("考题")) {
            return "quiz";
        }
        return "chat";
    }

    private String[] buildPrompt(String mode, Prepared p) {
        StringBuilder context = new StringBuilder();
        if (p.current != null) {
            context.append("【当前浏览的笔记】\n")
                    .append(tools.renderNoteBrief(p.current, true)).append("\n\n");
        }
        context.append("【笔记库中检索到的相关资料】\n");
        if (p.candidates.isEmpty()) {
            context.append("（无）\n");
        } else {
            int idx = 1;
            for (Note n : p.candidates) {
                context.append("【资料").append(idx++).append("】\n")
                        .append(tools.renderNoteBrief(n, false)).append("\n");
            }
        }
        if (!p.history.isEmpty()) {
            context.append("\n【近期对话】\n");
            for (Map<String, String> h : p.history) {
                String role = "user".equals(h.get("role")) ? "用户" : "助手";
                context.append(role).append("：").append(h.get("content")).append("\n");
            }
        }

        String system;
        String userSuffix;
        switch (mode) {
            case "outline" -> {
                system = """
                        你是 NoteAI 课程笔记复习规划助手。请依据提供的笔记资料输出一份 Markdown 复习提纲：
                        1. 按「核心概念 → 关键要点 → 典型例题/应用 → 易错点」分层组织；
                        2. 每个要点简洁可背诵，资料未覆盖的内容不要编造；
                        3. 提纲末尾给出 2~3 条复习建议。
                        """;
                userSuffix = "\n【用户需求】请基于以上资料整理一份复习提纲。";
            }
            case "quiz" -> {
                system = """
                        你是 NoteAI 出题官。请依据提供的笔记资料出 3~5 道单项选择题，Markdown 格式：
                        1. 题干考查核心概念或易混点，选项 4 个；
                        2. 每题末尾用「**参考答案：X**」标注，并附一句解析；
                        3. 资料不足时围绕主题泛化出题，但不要编造资料中明确不存在的结论。
                        """;
                userSuffix = "\n【用户需求】请基于以上资料出几道自测练习题。";
            }
            default -> {
                system = """
                        你是 NoteAI 课程笔记助手，服务于学生个人笔记库。请严格遵守：
                        1. 只能依据下方提供的笔记资料回答；资料未覆盖的内容，明确说明“你的笔记库里暂未收录该知识点”，不要编造笔记标题、作者或结论。
                        2. 回答用中文，条理清晰，优先用 Markdown 列表或分点；引用资料时标注【资料1】【资料2】。
                        3. 若用户在问总结、相似笔记或概念关联，优先基于资料归纳；必要时给出复习建议或自测方向。
                        4. 不要输出与笔记学习无关的闲聊。
                        """;
                userSuffix = "\n【用户问题】\n" + p.rawMessage;
            }
        }
        return new String[]{system, context.append(userSuffix).toString()};
    }

    // ---------- 本地规则降级 ----------

    private String fallbackText(String mode, Prepared p) {
        return switch (mode) {
            case "outline" -> fallbackOutline(p);
            case "quiz" -> fallbackQuiz(p);
            default -> fallbackChat(p);
        };
    }

    private String fallbackChat(Prepared p) {
        StringBuilder sb = new StringBuilder();
        boolean summarize = p.rawMessage.contains("总结") || p.rawMessage.contains("要点") || p.rawMessage.contains("概括");
        boolean related = p.rawMessage.contains("相似") || p.rawMessage.contains("相关")
                || p.rawMessage.contains("关联") || p.rawMessage.contains("图谱");

        if (p.current != null) {
            sb.append("## 关于《").append(p.current.getTitle()).append("》\n\n");
            sb.append("- 学科主题：").append(p.current.getSubjectName()).append(" / ").append(p.current.getTopicName()).append("\n");
            if (p.current.getSummary() != null && !p.current.getSummary().isBlank()) {
                sb.append("- 内容摘要：").append(p.current.getSummary()).append("\n");
            }
            List<String> tags = tools.findTagsSafe(p.current.getId());
            if (!tags.isEmpty()) sb.append("- 标签：").append(String.join("、", tags)).append("\n");
            sb.append("\n");
        }
        if (summarize || p.current != null) {
            sb.append("### 学习建议\n")
                    .append("- 先抓住该主题的核心定义，再结合笔记中的例题或案例巩固；\n")
                    .append("- 把要点整理成可迁移的方法条目，纳入个人知识图谱；\n")
                    .append("- 可自测：用自己的话复述概念，并举一个典型例子。\n\n");
        }
        List<Note> relatedNotes = p.candidates.stream()
                .filter(n -> p.current == null || !n.getId().equals(p.current.getId()))
                .toList();
        if (related || !relatedNotes.isEmpty()) {
            sb.append("### 笔记库中的相关内容\n");
            if (relatedNotes.isEmpty()) {
                sb.append("暂未检索到其他相关笔记，你可以补充更多同主题笔记后再来提问。\n");
            } else {
                int i = 1;
                for (Note n : relatedNotes) {
                    sb.append(i++).append(". **").append(n.getTitle())
                            .append("**（").append(n.getTopicName() == null ? "" : n.getTopicName()).append("）\n");
                }
            }
        }
        if (sb.toString().isBlank()) {
            sb.append("你的问题「").append(p.rawMessage).append("」在当前笔记库中暂未检索到直接资料。")
                    .append("你可以换一个关键词，或先打开一篇相关笔记再向我提问。");
        }
        return sb.toString();
    }

    private String fallbackOutline(Prepared p) {
        String title = p.current != null ? p.current.getTitle() : (p.candidates.isEmpty() ? "当前主题" : p.candidates.get(0).getTitle());
        String topic = p.current != null ? p.current.getTopicName()
                : (p.candidates.isEmpty() ? "" : p.candidates.get(0).getTopicName());
        StringBuilder sb = new StringBuilder();
        sb.append("## 《").append(title).append("》复习提纲\n\n");
        if (topic != null && !topic.isBlank()) sb.append("- 所属主题：").append(topic).append("\n");
        String summary = p.current != null ? p.current.getSummary()
                : (p.candidates.isEmpty() ? "" : p.candidates.get(0).getSummary());
        if (summary != null && !summary.isBlank()) sb.append("- 内容概览：").append(summary).append("\n");
        sb.append("\n### 一、核心概念\n- 围绕「").append(title).append("」的定义与基本特征建立认识。\n");
        sb.append("### 二、关键要点\n- 梳理该主题下的主要方法、性质与相互关系；\n- 结合笔记中的案例理解适用场景。\n");
        sb.append("### 三、典型应用\n- 用概念解释一个典型例子，完成从理解到迁移。\n");
        sb.append("### 四、易错点\n- 注意易混概念的边界，避免张冠李戴。\n\n");
        sb.append("### 复习建议\n- 先通读提纲回忆细节，再合上讲义复述要点；\n- 配合自测题检验掌握程度；\n- 把关联知识点补充进个人知识图谱。");
        return sb.toString();
    }

    private String fallbackQuiz(Prepared p) {
        String topic = p.current != null ? p.current.getTopicName()
                : (p.candidates.isEmpty() ? "本主题" : p.candidates.get(0).getTopicName());
        StringBuilder sb = new StringBuilder();
        sb.append("## 《").append(topic).append("》自测练习\n\n");
        sb.append("**1. 下列哪一项最符合「").append(topic).append("」的核心特征？**\n")
                .append("- A. 与定义无关的泛化描述\n- B. 反映该主题的基本概念与性质\n- C. 仅适用于个别特殊场景\n- D. 与其他概念完全等价\n\n")
                .append("**参考答案：B**\n解析：应抓住主题的基本概念与性质，排除无关、特殊化与等价混淆项。\n\n");
        sb.append("**2. 学习「").append(topic).append("」时，最合理的做法是？**\n")
                .append("- A. 只背结论，不理解案例\n- B. 先理解概念，再结合例题巩固\n- C. 跳过易混点直接做题\n- D. 不整理知识之间的关联\n\n")
                .append("**参考答案：B**\n解析：概念理解 + 案例巩固 + 关联梳理是更稳妥的复习路径。\n\n");
        sb.append("**3. 遇到易混概念时，应当？**\n")
                .append("- A. 混为一谈\n- B. 比较二者边界与适用场景\n- C. 只记其中一个\n- D. 忽略差异\n\n")
                .append("**参考答案：B**\n解析：明确概念边界与适用场景，才能避免张冠李戴。");
        return sb.toString();
    }

    // ---------- SSE 推送 ----------

    private void streamFallback(SseEmitter emitter, Prepared p, String mode,
                                 StringBuilder accumulated, Runnable onComplete) {
        String text = fallbackText(mode, p);
        accumulated.append(text);
        // 按句分段推送，模拟流式效果
        String[] chunks = text.split("(?<=。|\\n)");
        int idx = 0;
        for (String chunk : chunks) {
            if (chunk == null || chunk.isEmpty()) continue;
            sendDelta(emitter, chunk, p, "fallback");
            idx++;
        }
        onComplete.run();
    }

    private void sendDelta(SseEmitter emitter, String delta, Prepared p, String source) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("delta", delta);
        data.put("sessionId", p.sessionId);
        data.put("source", source);
        sendEvent(emitter, "message", data);
    }

    private void sendEvent(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (IOException e) {
            log.warn("SSE 推送失败: {}", e.getMessage());
        }
    }

    /** 智能体内部上下文 */
    private static final class Prepared {
        final String sessionId;
        final String rawMessage;
        final Note current;
        final List<Note> candidates;
        final List<AgentSourceRef> sources;
        final List<Map<String, String>> history;

        Prepared(String sessionId, String rawMessage, Note current, List<Note> candidates,
                 List<AgentSourceRef> sources, List<Map<String, String>> history) {
            this.sessionId = sessionId;
            this.rawMessage = rawMessage;
            this.current = current;
            this.candidates = candidates;
            this.sources = sources;
            this.history = history;
        }
    }
}
