package com.noteai.log;

import com.noteai.mapper.OperationLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 每天凌晨 03:30 清理超过 retentionDays 的数据库操作日志。
 * 文件日志的保留策略由 logback-spring.xml 的 maxHistory 控制。
 */
@Component
public class LogCleanupTask {
    private static final Logger log = LoggerFactory.getLogger(LogCleanupTask.class);

    private final OperationLogMapper mapper;
    private final LogProperties props;
    private final OperationLogRecorder recorder;

    public LogCleanupTask(OperationLogMapper mapper, LogProperties props, OperationLogRecorder recorder) {
        this.mapper = mapper;
        this.props = props;
        this.recorder = recorder;
    }

    @Scheduled(cron = "${noteai.log.cleanup-cron:0 30 3 * * ?}")
    public void cleanup() {
        int days = props.getRetentionDays();
        if (!props.isEnabled() || !props.isPersistToDb() || days <= 0) return;
        try {
            int deleted = mapper.deleteBefore(LocalDateTime.now().minusDays(days));
            log.info("定时清理操作日志 保留{}天 删除{}条", days, deleted);
            recorder.recordSystem("日志模块", "定时清理历史操作日志", "保留" + days + "天，删除" + deleted + "条");
        } catch (Exception e) {
            log.warn("定时清理操作日志失败: {}", e.getMessage());
        }
    }
}
