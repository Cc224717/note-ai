package com.noteai.agent.dto;

/**
 * 智能体对话请求
 */
public class AgentChatRequest {
    /** 用户消息 */
    private String message;
    /** 当前浏览的笔记 ID（可选，用于携带笔记上下文） */
    private String noteId;
    /** 会话 ID（可选，前端不传则后端生成并回传） */
    private String sessionId;
    /** 回答模式：chat 问答 / outline 复习提纲 / quiz 练习题；不传按消息意图识别 */
    private String mode;

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getNoteId() {
        return noteId;
    }

    public void setNoteId(String noteId) {
        this.noteId = noteId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }
}
