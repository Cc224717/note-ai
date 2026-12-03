package com.noteai.log;

import com.noteai.entity.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * 请求入口过滤器（最先执行、最后退出）：
 * <ol>
 *   <li>生成 / 透传 traceId（请求头 X-Trace-Id），写入 MDC 与响应头，贯穿本次请求所有日志；</li>
 *   <li>请求结束时输出一行访问日志（access.log）：方法、路径、状态码、耗时、用户、IP、业务码、请求体；</li>
 *   <li>超过 slowApiMs 的请求写入 slow.log；</li>
 *   <li>请求结束清理 MDC，防止线程复用导致串号。</li>
 * </ol>
 * 注意：不包装 Response，避免破坏 SSE 流式输出。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {
    private static final Logger ACCESS = LoggerFactory.getLogger(LogNames.ACCESS);
    private static final Logger SLOW = LoggerFactory.getLogger(LogNames.SLOW);

    private final LogProperties props;

    public RequestTraceFilter(LogProperties props) {
        this.props = props;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceId = TraceContext.sanitizeIncoming(request.getHeader(TraceContext.TRACE_HEADER));
        if (traceId == null) traceId = TraceContext.newTraceId();
        String ip = ClientIpUtil.resolve(request);

        MDC.put(TraceContext.TRACE_ID, traceId);
        if (ip != null) MDC.put(TraceContext.CLIENT_IP, ip);
        request.setAttribute(TraceContext.TRACE_ID, traceId);
        response.setHeader(TraceContext.TRACE_HEADER, traceId);

        String path = request.getRequestURI();
        boolean record = props.isEnabled() && props.isAccessLog() && !props.isIgnored(path);
        if (!record) {
            try {
                chain.doFilter(request, response);
            } finally {
                TraceContext.clear();
            }
            return;
        }

        HttpServletRequest req = request;
        boolean captureBody = props.isLogRequestBody() && hasBody(request) && !isMultipart(request);
        if (captureBody) {
            req = new ContentCachingRequestWrapper(request, Math.max(1024, props.getMaxBodyLength() * 4));
        }

        if (ACCESS.isDebugEnabled()) {
            ACCESS.debug("→ {} {}{} ip={}", request.getMethod(), path, query(request), ip);
        }

        long start = System.nanoTime();
        Throwable failure = null;
        try {
            chain.doFilter(req, response);
        } catch (IOException | ServletException | RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            long cost = (System.nanoTime() - start) / 1_000_000;
            try {
                logAccess(req, request, response, cost, failure, captureBody);
            } catch (Exception e) {
                logger.warn("访问日志输出失败: " + e);
            } finally {
                TraceContext.clear();
            }
        }
    }

    private void logAccess(HttpServletRequest req, HttpServletRequest original, HttpServletResponse response,
                           long cost, Throwable failure, boolean captureBody) {
        int status = failure != null && response.getStatus() < 400 ? 500 : response.getStatus();
        String user = describeUser(original.getAttribute("currentUser"));
        Object biz = original.getAttribute(LogNames.ATTR_RESULT_CODE);
        Object op = original.getAttribute(LogNames.ATTR_OPERATION);
        String body = captureBody ? readBody(req) : null;
        boolean async = original.isAsyncStarted();

        String line = "{} {}{} status={} cost={}ms ip={} user={} biz={} op=\"{}\" size={} ua=\"{}\"{}{}{}";
        Object[] args = {
                original.getMethod(), original.getRequestURI(), query(original), status, cost,
                ClientIpUtil.resolve(original), user, biz == null ? "-" : biz, op == null ? "-" : op,
                original.getContentLengthLong(), shortUa(original.getHeader("User-Agent")),
                body == null ? "" : " body=" + body,
                async ? " async=true" : "",
                failure == null ? "" : " error=" + failure.getClass().getSimpleName() + ":" + failure.getMessage()
        };
        if (status >= 500) {
            ACCESS.error(line, args);
        } else if (status >= 400) {
            ACCESS.warn(line, args);
        } else {
            ACCESS.info(line, args);
        }

        if (cost >= props.getSlowApiMs()) {
            SLOW.warn("慢请求 {} {}{} status={} cost={}ms user={}", original.getMethod(), original.getRequestURI(),
                    query(original), status, cost, user);
        }
    }

    private String readBody(HttpServletRequest req) {
        if (!(req instanceof ContentCachingRequestWrapper w)) return null;
        byte[] buf = w.getContentAsByteArray();
        if (buf.length == 0) return null;
        Charset cs = StandardCharsets.UTF_8;
        String enc = w.getCharacterEncoding();
        try {
            if (enc != null) cs = Charset.forName(enc);
        } catch (Exception ignored) {
            // 使用默认 UTF-8
        }
        return LogMasker.safeBody(new String(buf, cs), props.getMaxBodyLength(), props.getMaxFieldLength());
    }

    private boolean hasBody(HttpServletRequest r) {
        String m = r.getMethod();
        return "POST".equalsIgnoreCase(m) || "PUT".equalsIgnoreCase(m) || "PATCH".equalsIgnoreCase(m)
                || "DELETE".equalsIgnoreCase(m);
    }

    private boolean isMultipart(HttpServletRequest r) {
        String ct = r.getContentType();
        return ct != null && ct.toLowerCase().startsWith("multipart/");
    }

    private String query(HttpServletRequest r) {
        String q = r.getQueryString();
        return q == null ? "" : "?" + LogMasker.truncate(LogMasker.maskText(q), 500);
    }

    private String describeUser(Object u) {
        if (u instanceof User user) return user.getUsername() + "(" + user.getRole() + ")";
        return "anonymous";
    }

    private String shortUa(String ua) {
        if (ua == null) return "-";
        String s = ua.replace('"', '\'');
        return s.length() > 100 ? s.substring(0, 100) : s;
    }
}
