package com.noteai.log;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 日志模块配置，对应 application.yml 中的 {@code noteai.log.*}。
 */
@Data
@Component
@ConfigurationProperties(prefix = "noteai.log")
public class LogProperties {
    /** 总开关：关闭后不再记录访问日志 / 操作日志 / Service 日志 / SQL 日志 */
    private boolean enabled = true;

    /** 日志文件目录（同时被 logback-spring.xml 使用） */
    private String fileDir = "logs";

    /** 是否输出 HTTP 访问日志（access.log） */
    private boolean accessLog = true;

    /** 访问日志是否带请求体（已脱敏并截断） */
    private boolean logRequestBody = true;

    /** 是否记录 Service 层方法调用日志（DEBUG 级别输出入参与耗时） */
    private boolean serviceLog = true;

    /** 是否记录 SQL 日志（sql.log） */
    private boolean sqlLog = true;

    /** 是否把操作日志写入数据库 */
    private boolean persistToDb = true;

    /** 是否记录“查询类”操作（GET）到数据库；关闭可显著减少数据量 */
    private boolean recordQuery = true;

    /** 启动时自动建表 operation_logs（等价于执行 sql/upgrade_add_operation_logs.sql） */
    private boolean autoCreateTable = true;

    /** 请求体最大记录字符数 */
    private int maxBodyLength = 2000;

    /** 操作日志入参 JSON 最大字符数 */
    private int maxParamLength = 2000;

    /** 单个字符串字段最大字符数（例如笔记正文），超出部分截断 */
    private int maxFieldLength = 200;

    /** 慢接口阈值（毫秒），超过则写入 slow.log 并 WARN */
    private long slowApiMs = 1000;

    /** 慢 Service 方法阈值（毫秒） */
    private long slowMethodMs = 500;

    /** 慢 SQL 阈值（毫秒） */
    private long slowSqlMs = 300;

    /** 数据库操作日志保留天数，<=0 表示永不自动清理 */
    private int retentionDays = 90;

    /** 异步写库队列容量，队列满时丢弃入库（文件审计日志仍保留）并告警 */
    private int queueCapacity = 5000;

    /** 不记录访问日志 / 操作日志的路径前缀 */
    private List<String> ignorePaths = List.of(
            "/api/health", "/swagger", "/v3/api-docs", "/webjars", "/uploads/", "/favicon.ico", "/error");

    public boolean isIgnored(String path) {
        if (path == null) return false;
        for (String p : ignorePaths) {
            if (path.startsWith(p)) return true;
        }
        return false;
    }
}
