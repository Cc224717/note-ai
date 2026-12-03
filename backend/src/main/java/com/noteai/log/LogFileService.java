package com.noteai.log;

import com.noteai.common.BizException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 日志文件浏览：列出 logs/ 下的日志文件、读取末尾 N 行、下载。
 * 只允许访问日志目录顶层 *.log 文件，文件名严格白名单校验，杜绝路径穿越。
 */
@Component
public class LogFileService {
    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9._-]+\\.log$");
    private static final int MAX_LINES = 2000;
    /** 最多回读的字节数，防止巨大文件占用内存 */
    private static final long MAX_TAIL_BYTES = 4L * 1024 * 1024;

    private static final Map<String, String> DESCRIPTIONS = Map.of(
            "app.log", "应用综合日志",
            "error.log", "错误日志（含堆栈）",
            "access.log", "HTTP 访问日志",
            "audit.log", "操作审计日志",
            "sql.log", "SQL 日志",
            "security.log", "安全事件日志",
            "slow.log", "慢接口 / 慢方法 / 慢 SQL"
    );

    private final LogProperties props;

    public LogFileService(LogProperties props) {
        this.props = props;
    }

    public List<Map<String, Object>> list() throws IOException {
        Path dir = baseDir();
        List<Map<String, Object>> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isRegularFile)
                    .filter(p -> SAFE_NAME.matcher(p.getFileName().toString()).matches())
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .forEach(p -> {
                        Map<String, Object> m = new LinkedHashMap<>();
                        String name = p.getFileName().toString();
                        m.put("name", name);
                        m.put("description", DESCRIPTIONS.getOrDefault(name, "日志文件"));
                        try {
                            m.put("size", Files.size(p));
                            m.put("modifiedAt", LocalDateTime.ofInstant(
                                    Instant.ofEpochMilli(Files.getLastModifiedTime(p).toMillis()), ZoneId.systemDefault()));
                        } catch (IOException e) {
                            m.put("size", 0);
                        }
                        out.add(m);
                    });
        }
        return out;
    }

    /**
     * 读取文件末尾若干行。
     *
     * @param lines   返回的最大行数（1~2000）
     * @param keyword 非空则只保留包含该关键字的行（忽略大小写）
     * @param level   非空则只保留包含该级别（ERROR/WARN/INFO/DEBUG）的行
     */
    public Map<String, Object> tail(String name, int lines, String keyword, String level) throws IOException {
        Path file = resolve(name);
        int max = Math.min(MAX_LINES, Math.max(1, lines));
        long size = Files.size(file);
        long readBytes = Math.min(size, MAX_TAIL_BYTES);

        byte[] buf = new byte[(int) readBytes];
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            raf.seek(size - readBytes);
            raf.readFully(buf);
        }
        String text = new String(buf, StandardCharsets.UTF_8);
        String[] all = text.split("\\r?\\n");
        int from = 0;
        // 回读起点可能落在一行中间，丢弃第一行残片
        if (readBytes < size && all.length > 1) from = 1;

        String kw = keyword == null || keyword.isBlank() ? null : keyword.toLowerCase(Locale.ROOT);
        String lv = level == null || level.isBlank() ? null : level.toUpperCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (int i = from; i < all.length; i++) {
            String line = all[i];
            if (line.isEmpty()) continue;
            if (kw != null && !line.toLowerCase(Locale.ROOT).contains(kw)) continue;
            if (lv != null && !line.contains(lv)) continue;
            result.add(line);
        }
        if (result.size() > max) {
            result = new ArrayList<>(result.subList(result.size() - max, result.size()));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("size", size);
        data.put("truncated", readBytes < size);
        data.put("lines", result);
        return data;
    }

    public Path resolve(String name) {
        if (name == null || !SAFE_NAME.matcher(name).matches()) {
            throw new BizException(400, "非法的日志文件名");
        }
        Path dir = baseDir();
        Path file = dir.resolve(name).normalize();
        if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
            throw new BizException(404, "日志文件不存在: " + name);
        }
        return file;
    }

    private Path baseDir() {
        return Paths.get(props.getFileDir()).toAbsolutePath().normalize();
    }
}
