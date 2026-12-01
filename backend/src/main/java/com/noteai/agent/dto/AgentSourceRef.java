package com.noteai.agent.dto;

/**
 * 回答引用的笔记来源（供前端渲染可点击卡片）
 */
public record AgentSourceRef(String id, String title, String subject, String topic, String summary) {
}
