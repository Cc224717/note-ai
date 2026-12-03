package com.noteai.user.controller;

import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import com.noteai.entity.User;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import com.noteai.user.service.NoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "普通用户-笔记")
@RestController
@RequestMapping("/api/notes")
public class NoteController {
    private static final Logger log = LoggerFactory.getLogger(NoteController.class);

    private final NoteService noteService;

    public NoteController(NoteService noteService) {
        this.noteService = noteService;
    }

    @Operation(summary = "笔记列表")
    @GetMapping
    public Result<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) Integer mine,
            HttpServletRequest request
    ) {
        boolean onlyMine = mine != null && mine == 1;
        User user = (User) request.getAttribute("currentUser");
        if (onlyMine && user == null) {
            return Result.fail(401, "未登录");
        }
        log.debug("笔记列表 page={} mine={}", page, onlyMine);
        return Result.ok(noteService.list(page, pageSize, keyword, subject, topic, onlyMine, user));
    }

    @Operation(summary = "Redis 热门笔记榜")
    @GetMapping("/hot")
    public Result<List<Map<String, Object>>> hot(@RequestParam(defaultValue = "10") int limit) {
        try {
            return Result.ok(noteService.hotNotes(Math.min(50, Math.max(1, limit))));
        } catch (Exception e) {
            log.error("热门榜查询失败: {}", e.getMessage());
            return Result.fail("热门榜暂不可用，请确认 Redis 已启动");
        }
    }

    @Operation(summary = "笔记详情（会写入 Redis 浏览热度）")
    @GetMapping("/{id}")
    public Result<?> detail(@PathVariable String id, HttpServletRequest request) {
        Map<String, Object> vo = noteService.detail(id, (User) request.getAttribute("currentUser"));
        if (vo == null) return Result.fail("笔记不存在");
        return Result.ok(vo);
    }

    @Operation(summary = "新建/更新笔记（普通用户）")
    @OperationLog(
            type = OperationType.SAVE,
            action = "保存笔记 #{#body['title']}",
            businessId = "#body['id'] ?: (#result?.data != null ? #result.data['id'] : null)"
    )
    @RequireRole({"student", "admin"})
    @PostMapping
    public Result<?> save(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        User user = (User) request.getAttribute("currentUser");
        try {
            log.info("保存笔记 user={}", user.getUsername());
            return Result.ok(noteService.save(body, user));
        } catch (SecurityException e) {
            return Result.fail(403, e.getMessage());
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "Spring AI：已保存笔记的结构化摘要/标签/图谱提示（非聊天）")
    @OperationLog(type = OperationType.AI, businessId = "#id", action = "AI结构化摘要 #{#id}")
    @GetMapping("/{id}/ai-summary")
    public Result<?> aiSummary(@PathVariable String id, HttpServletRequest request) {
        Map<String, Object> data = noteService.aiStructure(id, (User) request.getAttribute("currentUser"));
        if (data == null) return Result.fail("笔记不存在");
        return Result.ok(data);
    }

    @Operation(summary = "Spring AI：对编辑中的正文做结构化（尚未保存也可）")
    @OperationLog(type = OperationType.AI)
    @RequireRole({"student", "admin"})
    @PostMapping("/ai-structure")
    public Result<?> aiStructureDraft(@RequestBody Map<String, String> body) {
        log.info("AI 结构化草稿 title={}", body.get("title"));
        return Result.ok(noteService.aiStructureDraft(
                str(body.get("title")),
                str(body.get("subject")),
                str(body.get("topic")),
                str(body.get("content"))
        ));
    }

    @Operation(summary = "点赞 / 取消点赞")
    @OperationLog(type = OperationType.OTHER, businessId = "#id", action = "切换点赞 #{#id}")
    @RequireRole({"student", "admin"})
    @PostMapping("/{id}/like")
    public Result<?> toggleLike(@PathVariable String id, HttpServletRequest request) {
        try {
            return Result.ok(noteService.toggleLike(id, (User) request.getAttribute("currentUser")));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    @Operation(summary = "收藏 / 取消收藏")
    @OperationLog(type = OperationType.OTHER, businessId = "#id", action = "切换收藏 #{#id}")
    @RequireRole({"student", "admin"})
    @PostMapping("/{id}/favorite")
    public Result<?> toggleFavorite(@PathVariable String id, HttpServletRequest request) {
        try {
            return Result.ok(noteService.toggleFavorite(id, (User) request.getAttribute("currentUser")));
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        }
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
