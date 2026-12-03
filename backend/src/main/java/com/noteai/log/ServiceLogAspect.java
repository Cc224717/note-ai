package com.noteai.log;

import com.noteai.common.BizException;
import com.noteai.entity.User;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Service 层方法日志：对每个 public 方法记录 入参 → 返回摘要 → 耗时 / 异常。
 * <ul>
 *   <li>进入 / 退出：DEBUG（logger 名为目标类，可按类调节级别）</li>
 *   <li>业务异常（IllegalArgument / BizException / Security）：WARN 一行</li>
 *   <li>其它异常：同样 WARN 一行（调用方可能自行降级处理；未处理的异常由 GlobalExceptionHandler 以 ERROR + 堆栈输出）</li>
 *   <li>超过 slowMethodMs：WARN 写入 slow.log</li>
 * </ul>
 */
@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 100)
public class ServiceLogAspect {
    private static final Logger SLOW = LoggerFactory.getLogger(LogNames.SLOW);
    /** 同线程内嵌套调用的深度，用于缩进展示调用层级 */
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private final LogProperties props;

    public ServiceLogAspect(LogProperties props) {
        this.props = props;
    }

    @Around("(@within(org.springframework.stereotype.Service) || within(com.noteai.agent.AgentTools)) "
            + "&& within(com.noteai..*) && !within(com.noteai.log..*)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        if (!props.isEnabled() || !props.isServiceLog()) {
            return pjp.proceed();
        }
        Class<?> target = pjp.getTarget() == null ? pjp.getSignature().getDeclaringType() : pjp.getTarget().getClass();
        Logger logger = LoggerFactory.getLogger(target);
        String name = target.getSimpleName() + "." + pjp.getSignature().getName();
        int depth = DEPTH.get();
        String indent = "  ".repeat(Math.min(depth, 6));

        if (logger.isDebugEnabled()) {
            logger.debug("{}→ {} args={}", indent, name, argsJson(pjp));
        }

        DEPTH.set(depth + 1);
        long start = System.nanoTime();
        try {
            Object result = pjp.proceed();
            long cost = (System.nanoTime() - start) / 1_000_000;
            if (logger.isDebugEnabled()) {
                logger.debug("{}← {} cost={}ms result={}", indent, name, cost, summarize(result));
            }
            slowCheck(name, cost, null);
            return result;
        } catch (Throwable t) {
            long cost = (System.nanoTime() - start) / 1_000_000;
            // 调用方可能自行捕获并降级（如 Redis 不可用），因此这里统一 WARN；
            // 真正未被处理的异常由 GlobalExceptionHandler 以 ERROR + 堆栈输出（进入 error.log）
            if (t instanceof IllegalArgumentException || t instanceof BizException || t instanceof SecurityException) {
                logger.warn("{}✗ {} 业务异常 cost={}ms {}: {}", indent, name, cost, t.getClass().getSimpleName(), t.getMessage());
            } else {
                logger.warn("{}✗ {} 异常 cost={}ms {}: {}", indent, name, cost, t.getClass().getName(), t.getMessage());
            }
            slowCheck(name, cost, t);
            throw t;
        } finally {
            DEPTH.set(depth);
            if (depth == 0) DEPTH.remove();
        }
    }

    private void slowCheck(String name, long cost, Throwable t) {
        if (cost >= props.getSlowMethodMs()) {
            SLOW.warn("慢方法 {} cost={}ms{}", name, cost, t == null ? "" : " (异常结束)");
        }
    }

    private String argsJson(ProceedingJoinPoint pjp) {
        Object[] values = pjp.getArgs();
        if (values.length == 0) return "{}";
        String[] names = ((MethodSignature) pjp.getSignature()).getParameterNames();
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i++) {
            String n = names != null && i < names.length ? names[i] : "arg" + i;
            Object v = values[i];
            if (v instanceof MultipartFile f) {
                v = Map.of("filename", String.valueOf(f.getOriginalFilename()), "size", f.getSize());
            } else if (v instanceof User u) {
                // 当前用户对象含密码哈希等字段，仅记录标识
                v = "User(" + u.getUsername() + "/" + u.getRole() + ")";
            }
            map.put(n, LogMasker.maskValue(n, v, props.getMaxFieldLength()));
        }
        return LogMasker.toSafeJson(map, props.getMaxParamLength(), props.getMaxFieldLength());
    }

    private String summarize(Object r) {
        if (r == null) return "null";
        if (r instanceof java.util.Collection<?> c) return "List(size=" + c.size() + ")";
        if (r instanceof Map<?, ?> m) return "Map(keys=" + m.size() + ")";
        if (r instanceof CharSequence s) return "String(len=" + s.length() + ")";
        if (r instanceof Boolean || r instanceof Number) return String.valueOf(r);
        if (r instanceof User u) return "User(" + u.getUsername() + ")";
        return r.getClass().getSimpleName();
    }
}
