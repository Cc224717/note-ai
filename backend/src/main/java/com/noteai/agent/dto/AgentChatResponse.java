package com.noteai.agent.dto;

import java.util.List;

/**
 * 智能体对话响应
 */
public class AgentChatResponse {
    /** 智能体回答（Markdown） */
    private String reply;
    /** 引用的笔记来源 */
    private List<AgentSourceRef> sources;
    /** 会话 ID（前端后续请求带回） */
    private String sessionId;
    /** 回答来源：spring-ai 表示走大模型，fallback 表示本地规则降级 */
    private String source;

    public AgentChatResponse() {
    }

    public AgentChatResponse(String reply, List<AgentSourceRef> sources, String sessionId, String source) {
        this.reply = reply;
        this.sources = sources;
        this.sessionId = sessionId;
        this.source = source;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }

    public List<AgentSourceRef> getSources() {
        return sources;
    }

    public void setSources(List<AgentSourceRef> sources) {
        this.sources = sources;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
