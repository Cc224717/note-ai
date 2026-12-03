package com.noteai.log;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

/**
 * 操作日志查询条件（列表 / 导出共用）。
 */
@Data
public class OperationLogQuery {
    private int page = 1;
    private int pageSize = 20;
    /** 模糊匹配：操作、路径、用户名、对象 ID、入参、错误信息 */
    private String keyword;
    private String module;
    private String opType;
    /** true 成功 / false 失败 / null 全部 */
    private Boolean success;
    private String userId;
    private String username;
    private String ip;
    private String traceId;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    public int getOffset() {
        return (Math.max(1, page) - 1) * getLimit();
    }

    public int getLimit() {
        return Math.min(200, Math.max(1, pageSize));
    }
}
