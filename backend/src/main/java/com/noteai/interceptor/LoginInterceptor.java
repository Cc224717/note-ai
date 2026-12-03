package com.noteai.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noteai.common.Result;
import com.noteai.common.UserContext;
import com.noteai.entity.User;
import com.noteai.log.OperationLogRecorder;
import com.noteai.log.TraceContext;
import com.noteai.mapper.UserMapper;
import com.noteai.utils.TokenUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class LoginInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(LoginInterceptor.class);

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private OperationLogRecorder operationLogRecorder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();
        String method = request.getMethod();

        if (isPublic(path, method)) {
            bindUserIfPresent(request);
            return true;
        }

        String authorization = request.getHeader("Authorization");
        String uid = TokenUtil.parseUserId(authorization);
        if (uid == null) {
            boolean noToken = authorization == null || authorization.isBlank();
            String reason = noToken ? "未携带登录凭证" : "登录凭证无效或已被篡改";
            log.warn("鉴权失败 {} {} 原因={}", method, path, reason);
            operationLogRecorder.recordSecurity(request, "未登录访问受保护接口", 401, reason, null, null);
            writeUnauthorized(response);
            return false;
        }
        User user = userMapper.findById(uid);
        if (user == null) {
            log.warn("鉴权失败 {} {} 原因=凭证对应用户不存在 uid={}", method, path, uid);
            operationLogRecorder.recordSecurity(request, "未登录访问受保护接口", 401, "凭证对应的用户不存在 uid=" + uid, null, null);
            writeUnauthorized(response);
            return false;
        }
        if ("disabled".equalsIgnoreCase(user.getStatus())) {
            log.warn("鉴权失败 {} {} 原因=账号已禁用 user={}", method, path, user.getUsername());
            operationLogRecorder.recordSecurity(request, "已禁用账号访问接口", 403, "账号已被禁用", user, null);
            writeJson(response, 403, Result.fail(403, "账号已被禁用"));
            return false;
        }
        request.setAttribute("currentUser", user);
        UserContext.set(user);
        TraceContext.bindUser(user);
        log.debug("登录校验通过 path={} user={} role={}", path, user.getUsername(), user.getRole());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
        if (ex != null) {
            log.error("请求处理过程中出现未捕获异常 {} {}", request.getMethod(), request.getRequestURI(), ex);
        }
    }

    private boolean isPublic(String path, String method) {
        if (path.startsWith("/swagger") || path.startsWith("/v3/api-docs") || path.startsWith("/webjars")) {
            return true;
        }
        if (path.equals("/api/health")) return true;
        if (path.equals("/api/auth/login") || path.equals("/api/auth/register")) return true;
        // 退出登录：令牌可能已过期，仍允许调用以便留下登出审计记录
        if ("POST".equalsIgnoreCase(method) && path.equals("/api/auth/logout")) return true;
        if ("GET".equalsIgnoreCase(method) && (path.equals("/api/categories") || path.equals("/api/categories/tree"))) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.equals("/api/notes")) return true;
        if ("GET".equalsIgnoreCase(method) && path.equals("/api/notes/hot")) return true;
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/notes/[^/]+$")) return true;
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/notes/[^/]+/ai-summary$")) return true;
        if ("GET".equalsIgnoreCase(method) && (path.equals("/api/graph") || path.equals("/api/graph/notes"))) return true;
        if ("POST".equalsIgnoreCase(method) && path.equals("/api/graph/regenerate")) return true;
        // 智能体对话：匿名可访问，内部仅检索公开已发布笔记
        if ("POST".equalsIgnoreCase(method) &&
                (path.equals("/api/agent/chat") || path.equals("/api/agent/chat/stream"))) return true;
        if ("GET".equalsIgnoreCase(method) && path.startsWith("/uploads/")) return true;
        return false;
    }

    private void bindUserIfPresent(HttpServletRequest request) {
        String uid = TokenUtil.parseUserId(request.getHeader("Authorization"));
        if (uid == null) return;
        User user = userMapper.findById(uid);
        if (user != null) {
            request.setAttribute("currentUser", user);
            UserContext.set(user);
            TraceContext.bindUser(user);
        }
    }

    private void writeUnauthorized(HttpServletResponse response) throws Exception {
        writeJson(response, 401, Result.fail(401, "未登录或登录已过期"));
    }

    private void writeJson(HttpServletResponse response, int status, Result<?> body) throws Exception {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
