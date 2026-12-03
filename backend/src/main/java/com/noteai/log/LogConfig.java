package com.noteai.log;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 日志模块配置：开启定时任务（历史日志清理）。
 */
@Configuration
@EnableScheduling
public class LogConfig {
}
