package com.noteai.user.service;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.noteai.config.OssProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * 文件/图片存储：优先阿里云 OSS，未配置时降级本地 uploads（答辩可切到真实 OSS）
 */
@Service
public class OssStorageService {
    private static final Logger log = LoggerFactory.getLogger(OssStorageService.class);

    private final OssProperties props;

    @Value("${noteai.upload-dir:uploads}")
    private String uploadDir;

    public OssStorageService(OssProperties props) {
        this.props = props;
    }

    public String upload(MultipartFile file, String biz) throws IOException {
        String original = file.getOriginalFilename() == null ? "file.bin" : file.getOriginalFilename();
        if (biz == null || !biz.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("非法的 biz 参数");
        }
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0) ext = original.substring(dot).toLowerCase();
        if (!java.util.Set.of(".png", ".jpg", ".jpeg", ".gif", ".webp").contains(ext)) {
            throw new IllegalArgumentException("仅支持 png/jpg/jpeg/gif/webp 图片");
        }
        String objectName = (props.getDirPrefix() == null ? "noteai/" : props.getDirPrefix())
                + biz + "/" + UUID.randomUUID().toString().replace("-", "") + ext;

        if (canUseOss()) {
            return uploadToOss(file, objectName);
        }
        return uploadLocal(file, objectName);
    }

    private boolean canUseOss() {
        return props.isEnabled()
                && notBlank(props.getEndpoint())
                && notBlank(props.getAccessKeyId())
                && notBlank(props.getAccessKeySecret())
                && notBlank(props.getBucketName());
    }

    private String uploadToOss(MultipartFile file, String objectName) throws IOException {
        OSS client = new OSSClientBuilder().build(
                props.getEndpoint(), props.getAccessKeyId(), props.getAccessKeySecret());
        try {
            client.putObject(props.getBucketName(), objectName, file.getInputStream());
            String url;
            if (notBlank(props.getBaseUrl())) {
                url = trimSlash(props.getBaseUrl()) + "/" + objectName;
            } else {
                // https://bucket.endpoint-without-scheme/object
                String ep = props.getEndpoint().replace("https://", "").replace("http://", "");
                url = "https://" + props.getBucketName() + "." + ep + "/" + objectName;
            }
            log.info("OSS 上传成功 object={} url={}", objectName, url);
            return url;
        } finally {
            client.shutdown();
        }
    }

    private String uploadLocal(MultipartFile file, String objectName) throws IOException {
        Path base = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path dest = base.resolve(objectName).normalize();
        if (!dest.startsWith(base)) {
            throw new IllegalArgumentException("非法的文件路径");
        }
        Files.createDirectories(dest.getParent());
        file.transferTo(dest.toFile());
        String url = "/uploads/" + objectName.replace("\\", "/");
        log.warn("OSS 未启用，已降级本地存储 path={} url={}", dest, url);
        return url;
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private String trimSlash(String s) {
        if (s.endsWith("/")) return s.substring(0, s.length() - 1);
        return s;
    }
}
