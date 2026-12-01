package com.noteai.admin.controller;

import com.noteai.admin.service.AdminService;
import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "管理员-数据看板")
@RestController
@RequestMapping("/api/admin/dashboard")
@RequireRole({"admin"})
public class AdminDashboardController {
    private static final Logger log = LoggerFactory.getLogger(AdminDashboardController.class);

    private final AdminService adminService;

    public AdminDashboardController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "看板统计")
    @GetMapping
    public Result<Map<String, Object>> dashboard() {
        log.info("GET /api/admin/dashboard");
        return Result.ok(adminService.dashboard());
    }
}
