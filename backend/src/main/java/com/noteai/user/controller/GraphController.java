package com.noteai.user.controller;

import com.noteai.common.Result;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import com.noteai.user.service.NoteGraphService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "普通用户-知识图谱")
@RestController
@RequestMapping("/api/graph")
public class GraphController {

    private final NoteGraphService noteGraphService;

    public GraphController(NoteGraphService noteGraphService) {
        this.noteGraphService = noteGraphService;
    }

    @Operation(summary = "可选笔记列表（供图谱页选择）")
    @GetMapping("/notes")
    public Result<List<Map<String, Object>>> noteOptions() {
        return Result.ok(noteGraphService.listNoteOptions());
    }

    @Operation(summary = "生成知识点图谱（优先 noteId，其次 topicId，默认最新笔记）")
    @GetMapping
    public Result<Map<String, Object>> graph(
            @RequestParam(required = false) String noteId,
            @RequestParam(required = false) String topicId
    ) {
        String nid = trim(noteId);
        String tid = trim(topicId);
        if (!nid.isEmpty()) return Result.ok(noteGraphService.buildByNoteId(nid));
        if (!tid.isEmpty()) return Result.ok(noteGraphService.buildByTopicId(tid));
        return Result.ok(noteGraphService.buildDefault());
    }

    @Operation(summary = "重新生成知识点图谱")
    @OperationLog(
            type = OperationType.AI,
            action = "重新生成图谱",
            businessId = "#body != null ? (#body['noteId'] ?: #body['topicId']) : null"
    )
    @PostMapping("/regenerate")
    public Result<Map<String, Object>> regenerate(@RequestBody(required = false) Map<String, String> body) {
        String nid = body == null ? "" : trim(body.get("noteId"));
        String tid = body == null ? "" : trim(body.get("topicId"));
        if (!nid.isEmpty()) return Result.ok(noteGraphService.buildByNoteId(nid));
        if (!tid.isEmpty()) return Result.ok(noteGraphService.buildByTopicId(tid));
        return Result.fail("请指定 noteId 或 topicId");
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
