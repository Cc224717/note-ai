package com.noteai.log;

/**
 * 操作日志记录时机（对齐开源 operate-log 的 recordOn 设计）。
 * <p>
 * 与 {@link OperationLog#condition()} 取交集：先按本枚举短路，再求值 SpEL 条件。
 */
public enum RecordOn {
    /** 无论成功失败都记录（默认） */
    ALWAYS,
    /** 仅成功时记录（无异常且业务码为 0） */
    SUCCESS,
    /** 仅失败时记录（抛异常或业务码非 0） */
    FAILURE
}
