package com.noteai.log;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 操作日志运行时上下文（对齐 easy-log / log-record 的 LogRecordContext）。
 * <p>
 * 在被拦截方法执行过程中可写入额外变量，供注解中的 SpEL（{@code businessId} /
 * {@code action} 模板 / {@code condition}）读取，例如：
 * <pre>{@code
 * OperationLogContext.put("noteTitle", note.getTitle());
 * OperationLogContext.setBusinessId(note.getId());
 * }</pre>
 * 切面在 finally 中自动清理，避免线程池复用串号。
 */
public final class OperationLogContext {
    private static final ThreadLocal<Map<String, Object>> HOLDER = ThreadLocal.withInitial(LinkedHashMap::new);
    public static final String KEY_BUSINESS_ID = "businessId";
    public static final String KEY_DETAIL = "detail";

    private OperationLogContext() {}

    public static void put(String key, Object value) {
        if (key == null || key.isBlank()) return;
        HOLDER.get().put(key, value);
    }

    public static Object get(String key) {
        return HOLDER.get().get(key);
    }

    public static void setBusinessId(Object id) {
        put(KEY_BUSINESS_ID, id == null ? null : String.valueOf(id));
    }

    public static void setDetail(String detail) {
        put(KEY_DETAIL, detail);
    }

    /** 返回当前变量快照（只读）；供 SpEL 求值使用 */
    public static Map<String, Object> snapshot() {
        Map<String, Object> map = HOLDER.get();
        return map.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    public static void clear() {
        HOLDER.remove();
    }
}
