package com.noteai.log;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.nio.file.Paths;
import java.util.Arrays;

/**
 * 记录应用启动 / 关闭事件，并在启动时打印日志模块的实际配置，方便排查“日志去哪了”。
 */
@Component
public class ApplicationLifecycleLogger {
    private static final Logger log = LoggerFactory.getLogger(ApplicationLifecycleLogger.class);

    private final OperationLogRecorder recorder;
    private final LogProperties props;
    private final Environment env;

    public ApplicationLifecycleLogger(OperationLogRecorder recorder, LogProperties props, Environment env) {
        this.recorder = recorder;
        this.props = props;
        this.env = env;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        String port = env.getProperty("local.server.port", env.getProperty("server.port", "8080"));
        String profiles = Arrays.toString(env.getActiveProfiles());
        String logDir = Paths.get(props.getFileDir()).toAbsolutePath().normalize().toString();
        log.info("应用启动完成 port={} profiles={} java={} pid={}", port, profiles,
                System.getProperty("java.version"), ProcessHandle.current().pid());
        log.info("日志模块已启用 enabled={} 目录={} 入库={} 访问日志={} SQL日志={} 保留天数={}",
                props.isEnabled(), logDir, props.isPersistToDb(), props.isAccessLog(), props.isSqlLog(),
                props.getRetentionDays());
        recorder.recordSystem("系统", "应用启动",
                "port=" + port + " java=" + System.getProperty("java.version") + " logDir=" + logDir);
    }

    @EventListener(ContextClosedEvent.class)
    public void onClosed() {
        long uptimeSec = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
        log.info("应用正在关闭 uptime={}s", uptimeSec);
        recorder.recordSystem("系统", "应用关闭", "uptime=" + uptimeSec + "s");
    }
}
