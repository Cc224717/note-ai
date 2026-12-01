package com.noteai.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class TokenUtil {
    private static final String SECRET = "noteai-dev-secret";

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
