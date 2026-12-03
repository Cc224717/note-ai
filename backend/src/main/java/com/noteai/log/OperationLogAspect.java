package com.noteai.log;

import com.noteai.common.BizException;
import com.noteai.common.Result;
import com.noteai.common.UserContext;
import com.noteai.entity.OperationRecord;
import com.noteai.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.StringWriter;
import java.io.Writer;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 操作日志切面：自动记录所有 Controller 接口的每一次调用。
 * <p>
 * 能力对齐开源实践：
 * <ul>
 *   <li>RuoYi：异步落库、入参/出参开关、排除字段、耗时与异常堆栈</li>
 *   <li>operate-log：SpEL 业务 ID / 条件 / 描述模板、recordOn、日志异常隔离</li>
 *   <li>easy-log：{@link OperationLogContext} 运行时变量</li>
 * </ul>
 * 顺序必须在 {@code RoleAuthorizeAspect} 之外，这样越权被拒也能被记录。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class OperationLogAspect {
    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);
    private static final Logger SECURITY = LoggerFactory.getLogger(LogNames.SECURITY);
    private static final Logger SLOW = LoggerFactory.getLogger(LogNames.SLOW);

    private final OperationLogRecorder recorder;
    private final LogProperties props;

    public OperationLogAspect(OperationLogRecorder recorder, LogProperties props) {
        this.recorder = recorder;
        this.props = props;
    }

    @Around("@within(org.springframework.web.bind.annotation.RestController) && within(com.noteai..*) "
            + "&& !within(com.noteai.log..*)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        if (!props.isEnabled()) {
            return pjp.proceed();
        }

        HttpServletRequest request = currentRequest();
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        OperationLog ann = findAnnotation(method);

        if (request == null || (ann != null && ann.ignore()) || props.isIgnored(request.getRequestURI())) {
            return pjp.proceed();
        }
        OperationType type = resolveType(ann, request.getMethod());
        if (type == OperationType.QUERY && !props.isRecordQuery()) {
            return pjp.proceed();
        }

        OperationLogContext.clear();
        long start = System.nanoTime();
        Object result = null;
        Throwable error = null;
        try {
            result = pjp.proceed();
            return result;
        } catch (Throwable t) {
            error = t;
            throw t;
        } finally {
            long costMs = (System.nanoTime() - start) / 1_000_000;
            try {
                maybeRecord(pjp, method, ann, type, request, result, error, costMs);
            } catch (Throwable logError) {
                // 日志本身出错不能影响业务
                log.warn("构造操作日志失败: {}", logError.toString());
            } finally {
                OperationLogContext.clear();
            }
        }
    }

    // ------------------------------------------------------------------

    private void maybeRecord(ProceedingJoinPoint pjp, Method method, OperationLog ann, OperationType type,
                             HttpServletRequest request, Object result, Throwable error, long costMs) {
        boolean success = resolveSuccess(result, error);
        RecordOn recordOn = ann == null ? RecordOn.ALWAYS : ann.recordOn();
        if (recordOn == RecordOn.SUCCESS && !success) return;
        if (recordOn == RecordOn.FAILURE && success) return;

        EvaluationContext spelCtx = OperationLogSpel.buildContext(pjp, result, error, success);
        if (ann != null && !OperationLogSpel.matchCondition(ann.condition(), spelCtx)) {
            return;
        }

        OperationRecord r = buildRecord(pjp, method, ann, type, request, result, error, costMs, success, spelCtx);
        recorder.record(r);
        request.setAttribute(LogNames.ATTR_OPERATION, r.getAction());
        if (r.getResultCode() != null) {
            request.setAttribute(LogNames.ATTR_RESULT_CODE, r.getResultCode());
        }
        afterRecord(r, costMs);
    }

    private OperationRecord buildRecord(ProceedingJoinPoint pjp, Method method, OperationLog ann,
                                        OperationType type, HttpServletRequest request,
                                        Object result, Throwable error, long costMs, boolean success,
                                        EvaluationContext spelCtx) {
        OperationRecord r = new OperationRecord();
        OperationLogRecorder.fillFromRequest(r, request);

        r.setModule(resolveModule(method, ann));
        r.setAction(resolveAction(method, ann, spelCtx));
        r.setOpType(type.name());
        r.setHandler(method.getDeclaringClass().getSimpleName() + "#" + method.getName());
        r.setCostMs(costMs);
        r.setTargetId(resolveTarget(method, pjp.getArgs(), ann, spelCtx));

        Set<String> exclude = excludeNames(ann);
        Map<String, Object> args = collectArgs(pjp, method, exclude);
        if (ann == null || ann.recordParams()) {
            if (!args.isEmpty()) {
                r.setParams(LogMasker.toSafeJson(args, props.getMaxParamLength(), props.getMaxFieldLength()));
            }
        } else {
            r.setParams("(该接口配置为不记录入参)");
        }

        // ---- 用户 ----
        User user = UserContext.get();
        if (user == null) {
            Object attr = request.getAttribute("currentUser");
            if (attr instanceof User u) user = u;
        }
        if (user != null) {
            r.setUserId(user.getId());
            r.setUsername(user.getUsername());
            r.setRole(user.getRole());
        }

        // ---- 结果 ----
        if (error != null) {
            r.setSuccess(false);
            if (error instanceof BizException be) {
                r.setResultCode(be.getCode());
            } else if (error instanceof SecurityException) {
                r.setResultCode(403);
            } else {
                r.setResultCode(500);
            }
            r.setErrorMessage(error.getClass().getSimpleName() + ": " + error.getMessage());
            boolean expected = error instanceof BizException || error instanceof SecurityException
                    || error instanceof IllegalArgumentException;
            if (!expected) {
                r.setErrorStack(stackOf(error));
            }
            r.setResultSummary("抛出异常 " + error.getClass().getSimpleName());
        } else if (result instanceof Result<?> res) {
            Integer code = res.getCode();
            r.setResultCode(code);
            r.setSuccess(code != null && code == 0);
            if (!Boolean.TRUE.equals(r.getSuccess())) {
                r.setErrorMessage(res.getMessage());
            }
            if (ann != null && ann.recordResult()) {
                r.setResultSummary(LogMasker.toSafeJson(res, props.getMaxParamLength(), props.getMaxFieldLength()));
            } else {
                r.setResultSummary("code=" + code + " msg=" + res.getMessage() + " data=" + summarize(res.getData()));
            }
            if (user == null) {
                fillUserFromLoginResult(r, res.getData());
            }
        } else {
            r.setSuccess(true);
            r.setResultCode(0);
            if (ann != null && ann.recordResult() && result != null) {
                r.setResultSummary(LogMasker.toSafeJson(result, props.getMaxParamLength(), props.getMaxFieldLength()));
            } else {
                r.setResultSummary(result == null ? "void" : summarize(result));
            }
        }

        // Context 中写入的补充说明并入结果摘要
        Object detail = OperationLogContext.get(OperationLogContext.KEY_DETAIL);
        if (detail != null && !String.valueOf(detail).isBlank()) {
            String base = r.getResultSummary() == null ? "" : r.getResultSummary();
            r.setResultSummary((base.isEmpty() ? "" : base + " | ") + "detail=" + detail);
        }

        // 登录 / 注册失败时没有用户上下文，保留尝试的账号名，便于排查撞库
        if (r.getUserId() == null && (r.getUsername() == null)) {
            Object attempted = args.get("body");
            if (attempted instanceof Map<?, ?> m && m.get("username") != null) {
                r.setUsername(String.valueOf(m.get("username")));
            }
        }
        return r;
    }

    /** 登录/注册成功时，用户在请求开始时尚未绑定，从返回值里补全 */
    private void fillUserFromLoginResult(OperationRecord r, Object data) {
        if (data instanceof Map<?, ?> m && m.get("userInfo") instanceof Map<?, ?> info) {
            Object id = info.get("id");
            Object username = info.get("username");
            Object role = info.get("role");
            if (id != null) r.setUserId(String.valueOf(id));
            if (username != null) r.setUsername(String.valueOf(username));
            if (role != null) r.setRole(String.valueOf(role));
        }
    }

    /** 记录后的附加动作：安全日志、慢接口、控制台摘要 */
    private void afterRecord(OperationRecord r, long costMs) {
        boolean ok = Boolean.TRUE.equals(r.getSuccess());
        OperationType type = OperationType.valueOf(r.getOpType());

        if (type == OperationType.LOGIN || type == OperationType.REGISTER || type == OperationType.LOGOUT) {
            String who = r.getUsername() == null ? "anonymous" : r.getUsername();
            if (ok) {
                SECURITY.info("{}成功 user={} role={} ip={} ua=\"{}\"", type.getLabel(), who, r.getRole(),
                        r.getIp(), shortUa(r.getUserAgent()));
            } else {
                SECURITY.warn("{}失败 user={} ip={} reason={} ua=\"{}\"", type.getLabel(), who, r.getIp(),
                        r.getErrorMessage(), shortUa(r.getUserAgent()));
            }
        } else if (!ok && r.getResultCode() != null && (r.getResultCode() == 401 || r.getResultCode() == 403)) {
            SECURITY.warn("越权/未授权访问被拒 user={} role={} ip={} req=\"{} {}\" code={} msg={}",
                    r.getUsername(), r.getRole(), r.getIp(), r.getHttpMethod(), r.getUri(),
                    r.getResultCode(), r.getErrorMessage());
        }

        if (costMs >= props.getSlowApiMs()) {
            SLOW.warn("慢接口 {} {} cost={}ms user={} handler={} op=\"{}\"", r.getHttpMethod(), r.getUri(),
                    costMs, r.getUsername(), r.getHandler(), r.getAction());
        }
    }

    // ------------------------------------------------------------------

    private boolean resolveSuccess(Object result, Throwable error) {
        if (error != null) return false;
        if (result instanceof Result<?> res) {
            return res.getCode() != null && res.getCode() == 0;
        }
        return true;
    }

    private OperationLog findAnnotation(Method method) {
        OperationLog ann = method.getAnnotation(OperationLog.class);
        if (ann == null) ann = method.getDeclaringClass().getAnnotation(OperationLog.class);
        return ann;
    }

    private OperationType resolveType(OperationLog ann, String httpMethod) {
        if (ann != null && ann.type() != OperationType.AUTO) return ann.type();
        return OperationType.fromHttpMethod(httpMethod);
    }

    private String resolveModule(Method method, OperationLog ann) {
        if (ann != null && !ann.module().isBlank()) return ann.module();
        Class<?> cls = method.getDeclaringClass();
        OperationLog classAnn = cls.getAnnotation(OperationLog.class);
        if (classAnn != null && !classAnn.module().isBlank()) return classAnn.module();
        Tag tag = cls.getAnnotation(Tag.class);
        if (tag != null && !tag.name().isBlank()) {
            String name = tag.name();
            int i = Math.max(name.lastIndexOf('-'), name.lastIndexOf('－'));
            return i >= 0 && i < name.length() - 1 ? name.substring(i + 1) : name;
        }
        return cls.getSimpleName();
    }

    private String resolveAction(Method method, OperationLog ann, EvaluationContext spelCtx) {
        if (ann != null && !ann.action().isBlank()) {
            return OperationLogSpel.evalTemplate(ann.action(), spelCtx);
        }
        Operation op = method.getAnnotation(Operation.class);
        if (op != null && !op.summary().isBlank()) return op.summary();
        return method.getName();
    }

    /**
     * 业务对象 ID 解析优先级：
     * 1) 注解 businessId SpEL；2) OperationLogContext；3) @PathVariable。
     */
    private String resolveTarget(Method method, Object[] args, OperationLog ann, EvaluationContext spelCtx) {
        if (ann != null && !ann.businessId().isBlank()) {
            String fromSpel = OperationLogSpel.toStringOrNull(OperationLogSpel.eval(ann.businessId(), spelCtx));
            if (fromSpel != null) return fromSpel;
        }
        Object fromCtx = OperationLogContext.get(OperationLogContext.KEY_BUSINESS_ID);
        if (fromCtx != null && !String.valueOf(fromCtx).isBlank()) {
            return String.valueOf(fromCtx);
        }
        Parameter[] params = method.getParameters();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < params.length && i < args.length; i++) {
            if (params[i].isAnnotationPresent(PathVariable.class) && args[i] != null) {
                ids.add(String.valueOf(args[i]));
            }
        }
        return ids.isEmpty() ? null : String.join(",", ids);
    }

    private Set<String> excludeNames(OperationLog ann) {
        if (ann == null || ann.excludeParamNames().length == 0) return Set.of();
        return new HashSet<>(Arrays.asList(ann.excludeParamNames()));
    }

    private Map<String, Object> collectArgs(ProceedingJoinPoint pjp, Method method, Set<String> exclude) {
        Object[] values = pjp.getArgs();
        String[] names = ((MethodSignature) pjp.getSignature()).getParameterNames();
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            if (v == null || isSkippable(v)) continue;
            String name = names != null && i < names.length ? names[i] : "arg" + i;
            if (exclude.contains(name)) continue;
            if (v instanceof MultipartFile f) {
                Map<String, Object> file = new LinkedHashMap<>();
                file.put("filename", f.getOriginalFilename());
                file.put("size", f.getSize());
                file.put("contentType", f.getContentType());
                map.put(name, file);
            } else {
                map.put(name, LogMasker.maskValue(name, v, props.getMaxFieldLength()));
            }
        }
        return map;
    }

    private boolean isSkippable(Object v) {
        return v instanceof ServletRequest || v instanceof ServletResponse || v instanceof BindingResult
                || v instanceof InputStream || v instanceof OutputStream
                || v instanceof Reader || v instanceof Writer
                || v instanceof java.security.Principal;
    }

    private String summarize(Object data) {
        if (data == null) return "null";
        if (data instanceof SseEmitter) return "SSE 流式响应";
        if (data instanceof Collection<?> c) return "List(size=" + c.size() + ")";
        if (data instanceof Map<?, ?> m) {
            String keys = m.keySet().stream().limit(8).map(String::valueOf).collect(Collectors.joining(","));
            Object total = m.get("total");
            Object id = m.get("id");
            String base = "Map(" + keys + ")";
            if (id != null) base += " id=" + id;
            if (total != null) base += " total=" + total;
            return base;
        }
        if (data instanceof CharSequence s) return "String(len=" + s.length() + ")";
        if (data instanceof Boolean || data instanceof Number) return String.valueOf(data);
        return data.getClass().getSimpleName();
    }

    private String stackOf(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        String s = sw.toString();
        return s.length() > 4000 ? s.substring(0, 4000) : s;
    }

    private String shortUa(String ua) {
        if (ua == null) return "-";
        return ua.length() > 80 ? ua.substring(0, 80) : ua;
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }
}
