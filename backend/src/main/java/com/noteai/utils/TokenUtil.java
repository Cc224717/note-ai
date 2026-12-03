package com.noteai.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class TokenUtil {
    /** 密钥取自环境变量 NOTEAI_TOKEN_SECRET；未配置时每次启动随机生成（重启后旧 token 失效） */
    private static final String SECRET = System.getenv("NOTEAI_TOKEN_SECRET") != null
            && !System.getenv("NOTEAI_TOKEN_SECRET").isBlank()
            ? System.getenv("NOTEAI_TOKEN_SECRET")
            : java.util.UUID.randomUUID() + "" + java.util.UUID.randomUUID();
    /** token 有效期 7 天 */
    private static final long TTL_MS = 7L * 24 * 3600 * 1000;

    private TokenUtil() {}

    public static String create(String userId) {
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("{\"uid\":\"" + userId + "\",\"ts\":" + System.currentTimeMillis() + "}")
                        .getBytes(StandardCharsets.UTF_8));
        return payload + "." + sign(payload);
    }

    public static String parseUserId(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            return null;
        }
        if (!sign(parts[0]).equals(parts[1])) {
            return null;
        }
        String json = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        int t = json.indexOf("\"ts\":");
        if (t < 0) {
            return null;
        }
        try {
            String num = json.substring(t + 5).replaceAll("[^0-9].*$", "");
            if (System.currentTimeMillis() - Long.parseLong(num) > TTL_MS) {
                return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        int i = json.indexOf("\"uid\":\"");
        if (i < 0) {
            return null;
        }
        int start = i + 7;
        int end = json.indexOf('"', start);
        return end > start ? json.substring(start, end) : null;
    }

    private static String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
