package com.noteai.log;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 启动时自动创建 operation_logs 表（幂等）。
 * 等价于 backend/sql/upgrade_add_operation_logs.sql，已有数据库无需手工升级。
 */
@Component
@Order(0)
public class LogSchemaInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(LogSchemaInitializer.class);

    public static final String DDL = """
            CREATE TABLE IF NOT EXISTS operation_logs (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              trace_id VARCHAR(64) NULL COMMENT '链路ID',
              user_id VARCHAR(64) NULL,
              username VARCHAR(64) NOT NULL DEFAULT 'anonymous',
              role VARCHAR(16) NULL,
              module VARCHAR(64) NOT NULL DEFAULT '',
              action VARCHAR(255) NOT NULL DEFAULT '',
              op_type VARCHAR(16) NOT NULL DEFAULT 'OTHER',
              http_method VARCHAR(10) NULL,
              uri VARCHAR(500) NULL,
              query_string VARCHAR(1000) NULL,
              target_id VARCHAR(200) NULL,
              handler VARCHAR(255) NULL,
              params TEXT NULL,
              result_summary VARCHAR(500) NULL,
              success TINYINT NOT NULL DEFAULT 1,
              result_code INT NULL,
              error_message VARCHAR(1000) NULL,
              error_stack TEXT NULL,
              ip VARCHAR(64) NULL,
              user_agent VARCHAR(500) NULL,
              cost_ms BIGINT NOT NULL DEFAULT 0,
              created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
              INDEX idx_ol_created (created_at),
              INDEX idx_ol_user (user_id),
              INDEX idx_ol_username (username),
              INDEX idx_ol_module (module),
              INDEX idx_ol_type (op_type),
              INDEX idx_ol_success (success),
              INDEX idx_ol_trace (trace_id)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='操作日志'
            """;

    private final JdbcTemplate jdbc;
    private final LogProperties props;

    public LogSchemaInitializer(JdbcTemplate jdbc, LogProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.isEnabled() || !props.isAutoCreateTable()) return;
        try {
            jdbc.execute(DDL);
            log.info("操作日志表 operation_logs 已就绪");
        } catch (Exception e) {
            log.warn("自动创建 operation_logs 表失败，请手工执行 sql/upgrade_add_operation_logs.sql: {}", e.getMessage());
        }
    }
}
