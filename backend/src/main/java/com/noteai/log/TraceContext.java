package com.noteai.log;

import com.noteai.entity.User;
import org.slf4j.MDC;

import java.util.UUID;

/**
 * 请求链路上下文（基于 SLF4J MDC）：traceId / 用户 / IP。
 * 所有日志 pattern 均通过 %X{traceId} 输出，可据此串联一次请求的全部日志。
 */
public final class TraceContext {
    public static final String TRACE_ID = "traceId";
    public static final String USER_ID = "userId";
    public static final String USERNAME = "username";
    public static final String ROLE = "role";
    public static final String CLIENT_IP = "clientIp";

    public static final String TRACE_HEADER = "X-Trace-Id";

    private TraceContext() {}

    public static String newTraceId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /** 校验外部传入的 traceId，只允许字母数字及 -_，长度 8~64，防止日志注入 */
    public static String sanitizeIncoming(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.length() < 8 || s.length() > 64) return null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '-' || c == '_';
            if (!ok) return null;
        }
        return s;
    }

    public static String currentTraceId() {
        return MDC.get(TRACE_ID);
    }

    public static void bindUser(User user) {
        if (user == null) return;
        putIfNotNull(USER_ID, user.getId());
        putIfNotNull(USERNAME, user.getUsername());
        putIfNotNull(ROLE, user.getRole());
    }

    public static void clear() {
        MDC.remove(TRACE_ID);
        MDC.remove(USER_ID);
        MDC.remove(USERNAME);
        MDC.remove(ROLE);
        MDC.remove(CLIENT_IP);
    }

    private static void putIfNotNull(String key, String value) {
        if (value != null) MDC.put(key, value);
    }
}
