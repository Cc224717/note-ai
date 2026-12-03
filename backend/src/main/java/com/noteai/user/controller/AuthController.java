package com.noteai.user.controller;

import com.noteai.common.Result;
import com.noteai.entity.User;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import com.noteai.user.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "用户-认证")
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "登录")
    @OperationLog(type = OperationType.LOGIN, action = "用户登录 #{#body['username']}")
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        try {
            String username = trim(body.get("username"));
            String password = body.get("password") == null ? "" : body.get("password");
            log.info("登录请求 username={}", username);
            return Result.ok(authService.login(username, password));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "注册")
    @OperationLog(type = OperationType.REGISTER, action = "用户注册 #{#body['username']}")
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        try {
            String username = trim(body.get("username"));
            String password = body.get("password") == null ? "" : body.get("password");
            String nickname = trim(body.getOrDefault("nickname", username));
            log.info("注册请求 username={}", username);
            return Result.ok(authService.register(username, password, nickname));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "退出登录（令牌无状态，仅用于留下登出审计记录）")
    @OperationLog(type = OperationType.LOGOUT)
    @PostMapping("/logout")
    public Result<Boolean> logout(HttpServletRequest request) {
        User current = (User) request.getAttribute("currentUser");
        log.info("用户退出登录 user={}", current == null ? "anonymous(令牌已失效)" : current.getUsername());
        return Result.ok(true);
    }

    @Operation(summary = "更新个人资料")
    @OperationLog(type = OperationType.UPDATE)
    @PutMapping("/profile")
    public Result<Map<String, Object>> updateProfile(
            @RequestBody Map<String, String> body,
            HttpServletRequest request
    ) {
        User current = (User) request.getAttribute("currentUser");
        if (current == null) {
            return Result.fail(401, "未登录或登录已过期");
        }
        try {
            return Result.ok(authService.updateProfile(current, trim(body.get("nickname")), trim(body.get("avatar"))));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
