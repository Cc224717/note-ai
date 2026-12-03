package com.noteai.admin.controller;

import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import com.noteai.entity.OperationRecord;
import com.noteai.log.LogFileService;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationLogQuery;
import com.noteai.log.OperationLogService;
import com.noteai.log.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 日志中心：操作日志检索 / 统计 / 导出 / 清理，以及服务端日志文件在线查看。
 * 查询类接口标记 ignore，避免“查看日志本身也产生日志”；导出、清理、下载属于敏感操作，全部记录。
 */
@Tag(name = "管理员-日志中心")
@RestController
@RequestMapping("/api/admin/logs")
@RequireRole({"admin"})
public class AdminLogController {
    private static final Logger log = LoggerFactory.getLogger(AdminLogController.class);

    private final OperationLogService logService;
    private final LogFileService fileService;

    public AdminLogController(OperationLogService logService, LogFileService fileService) {
        this.logService = logService;
        this.fileService = fileService;
    }

    @Operation(summary = "操作日志分页检索")
    @OperationLog(ignore = true)
    @GetMapping
    public Result<Map<String, Object>> page(OperationLogQuery query) {
        return Result.ok(logService.page(query));
    }

    @Operation(summary = "操作日志详情（含入参与异常堆栈）")
    @OperationLog(ignore = true)
    @GetMapping("/{id:\\d+}")
    public Result<OperationRecord> detail(@PathVariable Long id) {
        OperationRecord r = logService.detail(id);
        if (r == null) return Result.fail("日志不存在");
        return Result.ok(r);
    }

    @Operation(summary = "筛选项（模块 / 操作类型）")
    @OperationLog(ignore = true)
    @GetMapping("/options")
    public Result<Map<String, Object>> options() {
        return Result.ok(logService.options());
    }

    @Operation(summary = "日志统计（趋势 / 分布 / 活跃用户 / 最慢操作）")
    @OperationLog(ignore = true)
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats(@RequestParam(defaultValue = "7") int days) {
        return Result.ok(logService.stats(days));
    }

    @Operation(summary = "导出操作日志 CSV（最多 1 万行）")
    @OperationLog(type = OperationType.EXPORT)
    @GetMapping("/export")
    public void export(OperationLogQuery query, HttpServletResponse response) throws IOException {
        String name = "operation-logs-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".csv";
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + name + "\"");
        int rows = logService.exportCsv(query, response.getWriter());
        log.info("导出操作日志 rows={} file={}", rows, name);
    }

    @Operation(summary = "清理历史操作日志（days=0 表示清空）")
    @OperationLog(type = OperationType.DELETE)
    @DeleteMapping("/clean")
    public Result<Map<String, Object>> clean(@RequestParam(defaultValue = "30") int days) {
        if (days < 0) return Result.fail("days 不能为负数");
        int deleted = logService.clean(days);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deleted", deleted);
        data.put("days", days);
        return Result.ok(data);
    }

    // ---------------- 服务端日志文件 ----------------

    @Operation(summary = "服务端日志文件列表")
    @OperationLog(ignore = true)
    @GetMapping("/files")
    public Result<List<Map<String, Object>>> files() throws IOException {
        return Result.ok(fileService.list());
    }

    @Operation(summary = "查看日志文件末尾 N 行（支持关键字 / 级别过滤）")
    @OperationLog(ignore = true)
    @GetMapping("/files/{name}/tail")
    public Result<Map<String, Object>> tail(
            @PathVariable String name,
            @RequestParam(defaultValue = "300") int lines,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String level
    ) throws IOException {
        return Result.ok(fileService.tail(name, lines, keyword, level));
    }

    @Operation(summary = "下载日志文件")
    @OperationLog(type = OperationType.DOWNLOAD, action = "下载日志文件 #{#name}", businessId = "#name")
    @GetMapping("/files/{name}/download")
    public void download(@PathVariable String name, HttpServletResponse response) throws IOException {
        Path file = fileService.resolve(name);
        response.setContentType("text/plain;charset=UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + URLEncoder.encode(name, StandardCharsets.UTF_8));
        response.setContentLengthLong(Files.size(file));
        try (OutputStream out = response.getOutputStream()) {
            Files.copy(file, out);
        }
    }
}
