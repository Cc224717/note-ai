package com.noteai.log;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 获取客户端真实 IP（兼容 Nginx / 代理常见头）。
 */
public final class ClientIpUtil {
    private static final String[] HEADERS = {
            "X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP"
    };

    private ClientIpUtil() {}

    public static String resolve(HttpServletRequest request) {
        if (request == null) return null;
        for (String h : HEADERS) {
            String v = request.getHeader(h);
            if (v != null && !v.isBlank() && !"unknown".equalsIgnoreCase(v)) {
                // X-Forwarded-For 可能是 "client, proxy1, proxy2"
                String first = v.split(",")[0].trim();
                if (!first.isEmpty()) return normalize(first);
            }
        }
        return normalize(request.getRemoteAddr());
    }

    private static String normalize(String ip) {
        if (ip == null) return null;
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) return "127.0.0.1";
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }
}
