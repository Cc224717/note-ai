package com.noteai.log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏 / 截断工具：
 * <ul>
 *   <li>敏感字段（password / token / secret 等）整体替换为 ******</li>
 *   <li>超长字符串（如笔记正文）截断，避免日志膨胀</li>
 *   <li>自由文本中的 “password=xxx / Bearer xxx / 64 位哈希” 做正则脱敏</li>
 * </ul>
 */
public final class LogMasker {
    public static final String MASK = "******";

    private static final int MAX_DEPTH = 6;
    private static final int MAX_ARRAY = 20;

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false)
            .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);

    private static final String[] SENSITIVE_KEYS = {
            "password", "passwd", "pwd", "token", "secret", "authorization",
            "apikey", "api_key", "api-key", "accesskey", "access_key", "access-key", "credential"
    };

    /** 分组：1=键及分隔符  2=带引号的值  3=不带引号的值（含 Bearer xxx） */
    private static final Pattern KEY_VALUE = Pattern.compile(
            "(?i)(\"?(?:password|passwd|pwd|token|secret|authorization|api[-_]?key|access[-_]?key(?:[-_]?(?:id|secret))?|credential)\"?\\s*[=:]\\s*)"
                    + "(?:(\"[^\"]*\")|(Bearer\\s+\\S+|[^\\s,;&}\\])\"]+))");
    private static final Pattern BEARER = Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._\\-]+");
    private static final Pattern HEX64 = Pattern.compile("\\b[a-fA-F0-9]{64}\\b");

    private LogMasker() {}

    public static boolean isSensitiveKey(String key) {
        if (key == null) return false;
        String k = key.toLowerCase(Locale.ROOT);
        for (String s : SENSITIVE_KEYS) {
            if (k.contains(s)) return true;
        }
        return false;
    }

    /** 自由文本脱敏（用于 logback 消息、请求体非 JSON 情况） */
    public static String maskText(String text) {
        if (text == null || text.isEmpty()) return text;
        // 保留原有引号：JSON 文本脱敏后仍是合法 JSON
        String out = KEY_VALUE.matcher(text).replaceAll(m ->
                Matcher.quoteReplacement(m.group(1) + (m.group(2) != null ? "\"" + MASK + "\"" : MASK)));
        out = BEARER.matcher(out).replaceAll("Bearer " + MASK);
        out = HEX64.matcher(out).replaceAll("[hash-masked]");
        return out;
    }

    public static String truncate(String s, int max) {
        if (s == null) return null;
        if (max <= 0 || s.length() <= max) return s;
        return s.substring(0, max) + "...(共" + s.length() + "字)";
    }

    /**
     * 把任意对象转为“脱敏 + 截断”后的 JSON 字符串。
     *
     * @param maxTotal 整个 JSON 的最大长度
     * @param maxField 单个字符串字段的最大长度
     */
    public static String toSafeJson(Object obj, int maxTotal, int maxField) {
        if (obj == null) return null;
        try {
            JsonNode node = obj instanceof JsonNode jn ? jn : MAPPER.valueToTree(obj);
            String json = MAPPER.writeValueAsString(sanitize(node, 0, maxField));
            return truncate(json, maxTotal);
        } catch (Exception e) {
            return truncate(maskText(String.valueOf(obj)), maxTotal);
        }
    }

    /** 请求体：JSON 则按字段脱敏，否则按文本脱敏，最后统一截断 */
    public static String safeBody(String raw, int maxTotal, int maxField) {
        if (raw == null || raw.isBlank()) return null;
        String t = raw.trim();
        if (t.startsWith("{") || t.startsWith("[")) {
            try {
                JsonNode node = MAPPER.readTree(t);
                return truncate(MAPPER.writeValueAsString(sanitize(node, 0, maxField)), maxTotal);
            } catch (Exception ignored) {
                // 非法 JSON，退化为文本处理
            }
        }
        return truncate(maskText(t.replaceAll("\\s+", " ")), maxTotal);
    }

    /** 对 Map 参数做脱敏，便于直接拼装日志 */
    public static Object maskValue(String key, Object value, int maxField) {
        if (isSensitiveKey(key)) return MASK;
        if (value instanceof String s) return truncate(s, maxField);
        return value;
    }

    private static JsonNode sanitize(JsonNode n, int depth, int maxField) {
        if (n == null || n.isNull() || n.isMissingNode()) return n;
        if (depth > MAX_DEPTH) return TextNode.valueOf("...");
        if (n.isObject()) {
            ObjectNode out = MAPPER.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> it = n.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                if (isSensitiveKey(e.getKey())) {
                    out.set(e.getKey(), TextNode.valueOf(MASK));
                } else {
                    out.set(e.getKey(), sanitize(e.getValue(), depth + 1, maxField));
                }
            }
            return out;
        }
        if (n.isArray()) {
            ArrayNode out = MAPPER.createArrayNode();
            int i = 0;
            for (JsonNode c : n) {
                if (i++ >= MAX_ARRAY) {
                    out.add("...(共" + n.size() + "项)");
                    break;
                }
                out.add(sanitize(c, depth + 1, maxField));
            }
            return out;
        }
        if (n.isTextual()) {
            String s = n.asText();
            return s.length() > maxField ? TextNode.valueOf(truncate(s, maxField)) : n;
        }
        return n;
    }
}
