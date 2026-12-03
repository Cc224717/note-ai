package com.noteai.log;

/**
 * 专用 Logger 名称，与 logback-spring.xml 中的 logger 一一对应。
 */
public final class LogNames {
    /** HTTP 访问日志 -> logs/access.log */
    public static final String ACCESS = "ACCESS";
    /** 操作审计日志 -> logs/audit.log */
    public static final String AUDIT = "AUDIT";
    /** SQL 日志 -> logs/sql.log */
    public static final String SQL = "SQL";
    /** 安全事件（登录、鉴权失败、越权） -> logs/security.log */
    public static final String SECURITY = "SECURITY";
    /** 慢接口 / 慢方法 / 慢 SQL -> logs/slow.log */
    public static final String SLOW = "SLOW";

    /** request attribute：本次请求对应的操作名称，供访问日志引用 */
    public static final String ATTR_OPERATION = "noteai.log.operation";
    /** request attribute：本次请求的业务返回码 */
    public static final String ATTR_RESULT_CODE = "noteai.log.resultCode";

    private LogNames() {}
}
