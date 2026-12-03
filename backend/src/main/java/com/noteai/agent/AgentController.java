package com.noteai.agent;

import com.noteai.agent.dto.AgentChatRequest;
import com.noteai.agent.dto.AgentChatResponse;
import com.noteai.common.Result;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 笔记智能体对话接口（RAG + 工具调用编排，支持流式推送）
 */
@Tag(name = "智能体")
@OperationLog(type = OperationType.AI)
@RestController
@RequestMapping("/api/agent")
public class AgentController {
    private static final Logger log = LoggerFactory.getLogger(AgentController.class);

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @Operation(summary = "智能体对话（基于个人笔记库检索增强）")
    @PostMapping("/chat")
    public Result<AgentChatResponse> chat(@RequestBody AgentChatRequest request) {
        log.debug("智能体对话 session={} noteId={}", request.getSessionId(), request.getNoteId());
        return Result.ok(agentService.chat(request));
    }

    @Operation(summary = "智能体流式对话（SSE 逐段推送）")
    @PostMapping("/chat/stream")
    public SseEmitter chatStream(@RequestBody AgentChatRequest request) {
        log.debug("智能体流式对话 session={} mode={}", request.getSessionId(), request.getMode());
        return agentService.streamChat(request);
    }
}
