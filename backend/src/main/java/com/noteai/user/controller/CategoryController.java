package com.noteai.user.controller;

import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import com.noteai.user.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "普通用户-分类")
@RestController
@RequestMapping("/api/categories")
public class CategoryController {
    private static final Logger log = LoggerFactory.getLogger(CategoryController.class);

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Operation(summary = "分类列表")
    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(categoryService.list());
    }

    @Operation(summary = "分类树")
    @GetMapping("/tree")
    public Result<List<Map<String, Object>>> tree() {
        return Result.ok(categoryService.tree());
    }

    @Operation(summary = "新建/更新分类")
    @OperationLog(
            type = OperationType.SAVE,
            action = "保存分类 #{#body['name']}",
            businessId = "#body['id'] ?: (#result?.data != null ? #result.data['id'] : null)"
    )
    @RequireRole({"student", "admin"})
    @PostMapping
    public Result<?> save(@RequestBody Map<String, Object> body) {
        try {
            log.info("保存分类");
            return Result.ok(categoryService.save(body));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "确保细分主题存在")
    @RequireRole({"student", "admin"})
    @PostMapping("/ensure-topic")
    public Result<?> ensureTopic(@RequestBody Map<String, String> body) {
        try {
            return Result.ok(categoryService.ensureTopic(str(body.get("subjectId")), str(body.get("topicName"))));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "删除分类")
    @OperationLog(type = OperationType.DELETE, businessId = "#id", action = "删除分类 #{#id}")
    @RequireRole({"student", "admin"})
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable String id) {
        try {
            categoryService.delete(id);
            return Result.ok(true);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
