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

import java.util.List;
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

    @Operation(summary = "审核列表")
    @GetMapping("/review")
    public Result<List<Map<String, Object>>> reviewList() {
        log.info("GET /api/admin/notes/review");
        return Result.ok(adminService.reviewList());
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
        try {
            adminService.review(id, approve);
            return Result.ok(true);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }
}
