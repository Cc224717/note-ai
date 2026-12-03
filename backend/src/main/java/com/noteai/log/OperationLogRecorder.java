package com.noteai.log;

import com.noteai.entity.OperationRecord;
import com.noteai.entity.User;
import com.noteai.mapper.OperationLogMapper;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 操作日志落地：同时写 <b>audit.log 文件</b> 与 <b>operation_logs 数据表</b>。
 * <ul>
 *   <li>文件审计日志同步提交给 logback（其内部为异步 appender），任何情况下都会保留；</li>
 *   <li>入库走独立单线程队列，不阻塞业务线程；数据库不可用 / 队列满时只告警，绝不影响业务。</li>
 * </ul>
 */
@Component
public class OperationLogRecorder {
    private static final Logger log = LoggerFactory.getLogger(OperationLogRecorder.class);
    private static final Logger AUDIT = LoggerFactory.getLogger(LogNames.AUDIT);
    private static final Logger SECURITY = LoggerFactory.getLogger(LogNames.SECURITY);

    private final OperationLogMapper mapper;
    private final LogProperties props;
    private final ThreadPoolExecutor executor;

    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong lastFailureLogAt = new AtomicLong();

    public OperationLogRecorder(OperationLogMapper mapper, LogProperties props) {
        this.mapper = mapper;
        this.props = props;
        this.executor = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(Math.max(100, props.getQueueCapacity())),
                r -> {
                    Thread t = new Thread(r, "op-log-writer");
                    t.setDaemon(true);
                    return t;
                },
                (r, e) -> {
                    long n = dropped.incrementAndGet();
                    if (n == 1 || n % 100 == 0) {
                        log.warn("操作日志入库队列已满，累计丢弃 {} 条（audit.log 文件仍有记录）", n);
                    }
                });
    }

    /** 记录一条操作日志（文件 + 数据库） */
    public void record(OperationRecord r) {
        if (r == null || !props.isEnabled()) return;
        normalize(r);
        writeAuditFile(r);
        if (props.isPersistToDb()) {
            executor.execute(() -> persist(r));
        }
    }

    /**
     * 记录“未进入 Controller”的安全事件，例如未登录访问、账号被禁用。
     */
    public void recordSecurity(HttpServletRequest request, String action, int code, String message,
                               User user, String attemptedUsername) {
        OperationRecord r = new OperationRecord();
        fillFromRequest(r, request);
        r.setModule("认证鉴权");
        r.setAction(action);
        r.setOpType(OperationType.SECURITY.name());
        r.setSuccess(false);
        r.setResultCode(code);
        r.setErrorMessage(message);
        r.setResultSummary("拒绝访问 code=" + code);
        r.setCostMs(0L);
        if (user != null) {
            r.setUserId(user.getId());
            r.setUsername(user.getUsername());
            r.setRole(user.getRole());
        } else if (attemptedUsername != null) {
            r.setUsername(attemptedUsername);
        }
        SECURITY.warn("{} code={} ip={} user={} {} {} msg={}", action, code, r.getIp(),
                r.getUsername() == null ? "anonymous" : r.getUsername(), r.getHttpMethod(), r.getUri(), message);
        record(r);
    }

    /** 记录系统级事件（启动、关闭、定时清理等） */
    public void recordSystem(String module, String action, String detail) {
        OperationRecord r = new OperationRecord();
        r.setModule(module);
        r.setAction(action);
        r.setOpType(OperationType.SYSTEM.name());
        r.setUsername("system");
        r.setSuccess(true);
        r.setResultCode(0);
        r.setResultSummary(detail);
        r.setCostMs(0L);
        r.setTraceId(TraceContext.currentTraceId());
        r.setCreatedAt(LocalDateTime.now());
        record(r);
    }

    /** 用请求信息填充 traceId / IP / UA / URI 等公共字段 */
    public static void fillFromRequest(OperationRecord r, HttpServletRequest request) {
        r.setCreatedAt(LocalDateTime.now());
        r.setTraceId(TraceContext.currentTraceId());
        if (request == null) return;
        if (r.getTraceId() == null) {
            Object attr = request.getAttribute(TraceContext.TRACE_ID);
            if (attr != null) r.setTraceId(String.valueOf(attr));
        }
        r.setHttpMethod(request.getMethod());
        r.setUri(request.getRequestURI());
        r.setQueryString(request.getQueryString());
        r.setIp(ClientIpUtil.resolve(request));
        r.setUserAgent(request.getHeader("User-Agent"));
    }

    public long getDroppedCount() {
        return dropped.get();
    }

    public int getQueueSize() {
        return executor.getQueue().size();
    }

    // ------------------------------------------------------------------

    private void persist(OperationRecord r) {
        try {
            mapper.insert(r);
        } catch (Exception e) {
            long now = System.currentTimeMillis();
            long last = lastFailureLogAt.get();
            // 数据库异常时限流告警，避免刷屏
            if (now - last > 60_000 && lastFailureLogAt.compareAndSet(last, now)) {
                log.warn("操作日志入库失败（已保留 audit.log 记录）: {}", rootMessage(e));
            }
        }
    }

    private void writeAuditFile(OperationRecord r) {
        boolean ok = Boolean.TRUE.equals(r.getSuccess());
        String who = r.getUsername() + (r.getRole() == null ? "" : "(" + r.getRole() + ")");
        String line = "op=\"{}\" type={} module={} user={} ip={} req=\"{}\" target={} success={} code={} cost={}ms result=\"{}\" error=\"{}\" params={}";
        String req = r.getHttpMethod() == null ? "-" : r.getHttpMethod() + " " + r.getUri();
        Object[] args = {
                r.getAction(), r.getOpType(), r.getModule(), who, nullToDash(r.getIp()),
                req, nullToDash(r.getTargetId()), ok, r.getResultCode(), r.getCostMs(),
                nullToDash(r.getResultSummary()), nullToDash(r.getErrorMessage()), nullToDash(r.getParams())
        };
        if (ok) {
            AUDIT.info(line, args);
        } else {
            AUDIT.warn(line, args);
        }
    }

    private void normalize(OperationRecord r) {
        if (r.getUsername() == null || r.getUsername().isBlank()) r.setUsername("anonymous");
        if (r.getModule() == null) r.setModule("");
        if (r.getAction() == null) r.setAction("");
        if (r.getOpType() == null) r.setOpType(OperationType.OTHER.name());
        if (r.getSuccess() == null) r.setSuccess(true);
        if (r.getCostMs() == null) r.setCostMs(0L);
        if (r.getCreatedAt() == null) r.setCreatedAt(LocalDateTime.now());
        r.setTraceId(cut(r.getTraceId(), 64));
        r.setUserId(cut(r.getUserId(), 64));
        r.setUsername(cut(r.getUsername(), 64));
        r.setRole(cut(r.getRole(), 16));
        r.setModule(cut(r.getModule(), 64));
        r.setAction(cut(r.getAction(), 255));
        r.setOpType(cut(r.getOpType(), 16));
        r.setHttpMethod(cut(r.getHttpMethod(), 10));
        r.setUri(cut(r.getUri(), 500));
        r.setQueryString(cut(LogMasker.maskText(r.getQueryString()), 1000));
        r.setTargetId(cut(r.getTargetId(), 200));
        r.setHandler(cut(r.getHandler(), 255));
        r.setResultSummary(cut(r.getResultSummary(), 500));
        r.setErrorMessage(cut(LogMasker.maskText(r.getErrorMessage()), 1000));
        r.setErrorStack(cut(LogMasker.maskText(r.getErrorStack()), 4000));
        r.setIp(cut(r.getIp(), 64));
        r.setUserAgent(cut(r.getUserAgent(), 500));
        r.setParams(cut(r.getParams(), Math.max(500, props.getMaxParamLength() + 200)));
    }

    private static String cut(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String nullToDash(String s) {
        return s == null || s.isEmpty() ? "-" : s;
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getClass().getSimpleName() + ": " + t.getMessage();
    }

    @PreDestroy
    public void shutdown() {
        // 应用关闭前尽量把队列中的日志写完
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("操作日志队列未能在 5 秒内写完，剩余 {} 条", executor.getQueue().size());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
