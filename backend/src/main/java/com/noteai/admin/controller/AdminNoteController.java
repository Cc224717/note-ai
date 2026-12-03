package com.noteai.admin.controller;

import com.noteai.admin.service.AdminService;
import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "管理员-内容审核")
@RestController
@RequestMapping("/api/admin/notes")
@RequireRole({"admin"})
public class AdminNoteController {
    private static final Logger log = LoggerFactory.getLogger(AdminNoteController.class);

    private final AdminService adminService;

    public AdminNoteController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "审核列表（分页）")
    @GetMapping("/review")
    public Result<Map<String, Object>> reviewList(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword
    ) {
        log.info("GET /api/admin/notes/review page={} size={} status={}", page, pageSize, status);
        return Result.ok(adminService.reviewList(page, pageSize, status, keyword));
    }

    @Operation(summary = "审核预览（含正文）")
    @GetMapping("/{id}")
    public Result<?> detail(@PathVariable String id) {
        log.info("GET /api/admin/notes/{}", id);
        try {
            return Result.ok(adminService.reviewDetail(id));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "审核通过/驳回")
    @OperationLog(
            type = OperationType.REVIEW,
            businessId = "#id",
            action = "#{#body['approve'] == true || #body['action'] == 'approve' ? '审核通过' : '审核驳回'} #{#id}"
    )
    @PostMapping("/{id}/review")
    public Result<?> review(@PathVariable String id, @RequestBody Map<String, Object> body) {
        boolean approve = Boolean.TRUE.equals(body.get("approve"))
                || "approve".equals(String.valueOf(body.get("action")));
        String reason = body.get("reason") == null ? "" : String.valueOf(body.get("reason"));
        try {
            adminService.review(id, approve, reason);
            return Result.ok(true);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "下架已发布笔记")
    @OperationLog(
            type = OperationType.REVIEW,
            businessId = "#id",
            action = "下架笔记 #{#id}"
    )
    @PostMapping("/{id}/offline")
    public Result<?> takeDown(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body == null || body.get("reason") == null
                ? ""
                : String.valueOf(body.get("reason"));
        try {
            adminService.takeDown(id, reason);
            return Result.ok(true);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }
}
