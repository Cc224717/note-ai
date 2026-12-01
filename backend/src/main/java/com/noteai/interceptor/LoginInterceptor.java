package com.noteai.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noteai.common.Result;
import com.noteai.common.UserContext;
import com.noteai.entity.User;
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

        String uid = TokenUtil.parseUserId(request.getHeader("Authorization"));
        if (uid == null) {
            writeUnauthorized(response);
            return false;
        }
        User user = userMapper.findById(uid);
        if (user == null) {
            writeUnauthorized(response);
            return false;
        }
        if ("disabled".equalsIgnoreCase(user.getStatus())) {
            writeJson(response, 403, Result.fail(403, "账号已被禁用"));
            return false;
        }
        request.setAttribute("currentUser", user);
        UserContext.set(user);
        log.debug("登录校验通过 path={} user={} role={}", path, user.getUsername(), user.getRole());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private boolean isPublic(String path, String method) {
        if (path.startsWith("/swagger") || path.startsWith("/v3/api-docs") || path.startsWith("/webjars")) {
            return true;
        }
        if (path.equals("/api/health")) return true;
        if (path.equals("/api/auth/login") || path.equals("/api/auth/register")) return true;
        if ("GET".equalsIgnoreCase(method) && (path.equals("/api/categories") || path.equals("/api/categories/tree"))) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.equals("/api/notes")) return true;
        if ("GET".equalsIgnoreCase(method) && path.equals("/api/notes/hot")) return true;
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/notes/[^/]+$")) return true;
        if ("GET".equalsIgnoreCase(method) && path.matches("/api/notes/[^/]+/ai-summary$")) return true;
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
