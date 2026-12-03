package com.noteai.user.controller;

import com.noteai.common.RequireRole;
import com.noteai.common.Result;
import com.noteai.log.OperationLog;
import com.noteai.log.OperationType;
import com.noteai.user.service.OssStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@Tag(name = "普通用户-文件上传(OSS)")
@RestController
@RequestMapping("/api/upload")
@RequireRole({"student", "admin"})
public class UploadController {
    private static final Logger log = LoggerFactory.getLogger(UploadController.class);

    private final OssStorageService ossStorageService;

    public UploadController(OssStorageService ossStorageService) {
        this.ossStorageService = ossStorageService;
    }

    @Operation(summary = "上传图片/文件到阿里云 OSS（未配置时降级本地）")
    @OperationLog(type = OperationType.UPLOAD, action = "上传文件 #{#file.originalFilename} biz=#{#biz}")
    @PostMapping
    public Result<Map<String, String>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "cover") String biz
    ) {
        if (file == null || file.isEmpty()) {
            return Result.fail("文件不能为空");
        }
        try {
            log.info("上传文件 name={} size={} biz={}", file.getOriginalFilename(), file.getSize(), biz);
            String url = ossStorageService.upload(file, biz);
            return Result.ok(Map.of("url", url));
        } catch (Exception e) {
            log.error("上传失败", e);
            return Result.fail("上传失败: " + e.getMessage());
        }
    }
}
