package com.noteai.admin.controller;

import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import com.noteai.admin.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "管理员-用户管理")
@RestController
@RequestMapping("/api/admin/users")
@RequireRole({"admin"})
public class AdminUserController {
    private static final Logger log = LoggerFactory.getLogger(AdminUserController.class);

    private final AdminService adminService;

    public AdminUserController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "用户列表（分页）")
    @GetMapping
    public Result<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status
    ) {
        log.info("GET /api/admin/users page={} size={}", page, pageSize);
        return Result.ok(adminService.listUsers(page, pageSize, keyword, role, status));
    }

    @Operation(summary = "启用/禁用用户")
    @OperationLog(
            type = OperationType.SECURITY,
            businessId = "#id",
            action = "#{'disabled'.equals(#body['status']) ? '禁用用户' : '启用用户'} #{#id}"
    )
    @PutMapping("/{id}/status")
    public Result<?> updateStatus(@PathVariable String id, @RequestBody Map<String, String> body) {
        try {
            adminService.setUserStatus(id, body.get("status"));
            return Result.ok(true);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "重置密码为 123456")
    @OperationLog(type = OperationType.SECURITY, businessId = "#id", action = "重置用户密码 #{#id}")
    @PostMapping("/{id}/reset-password")
    public Result<?> resetPassword(@PathVariable String id) {
        try {
            adminService.resetPassword(id);
            return Result.ok(true);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }
}
