package com.noteai.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志（表 operation_logs）：记录“谁、在何时、从哪里、做了什么、结果如何、耗时多久”。
 */
@Data
public class OperationRecord {
    private Long id;
    /** 链路 ID，可与 app.log / access.log / sql.log 关联 */
    private String traceId;
    private String userId;
    /** 未登录时为 anonymous；登录失败时为尝试登录的账号 */
    private String username;
    private String role;
    /** 模块，如 笔记 / 认证 / 用户管理 */
    private String module;
    /** 操作描述，如 保存笔记 */
    private String action;
    /** 操作类型，见 OperationType */
    private String opType;
    private String httpMethod;
    private String uri;
    private String queryString;
    /** 被操作对象 ID（取自路径参数） */
    private String targetId;
    /** 处理方法，类名#方法名 */
    private String handler;
    /** 入参 JSON（已脱敏、截断） */
    private String params;
    /** 返回值摘要 */
    private String resultSummary;
    private Boolean success;
    /** 业务返回码，0 为成功 */
    private Integer resultCode;
    private String errorMessage;
    private String errorStack;
    private String ip;
    private String userAgent;
    private Long costMs;
    private LocalDateTime createdAt;
}
