package com.noteai.log;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.ParserContext;
import org.springframework.expression.common.TemplateParserContext;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 操作日志 SpEL 求值（对齐 operate-log / easy-log）：
 * <ul>
 *   <li>方法参数按名称可直接引用，如 {@code #id}、{@code #body['title']}</li>
 *   <li>{@code #result} 为方法返回值；{@code #error} 为抛出的异常；{@code #success} 为是否成功</li>
 *   <li>{@code #ctx} 为 {@link OperationLogContext} 快照 Map</li>
 *   <li>模板语法用 {@code #{...}} 包裹，如 {@code "删除笔记 #{#id}"}</li>
 * </ul>
 * 求值失败时：条件视为通过、模板返回原文、业务 ID 返回 null，不阻断业务。
 */
public final class OperationLogSpel {
    private static final Logger log = LoggerFactory.getLogger(OperationLogSpel.class);
    private static final ExpressionParser PARSER = new SpelExpressionParser();
    private static final ParserContext TEMPLATE = new TemplateParserContext("#{", "}");
    private static final ParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();
    private static final Map<String, Expression> CACHE = new ConcurrentHashMap<>();

    private OperationLogSpel() {}

    public static EvaluationContext buildContext(ProceedingJoinPoint pjp, Object result, Throwable error, boolean success) {
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        Object root = pjp.getTarget();
        MethodBasedEvaluationContext ctx = new MethodBasedEvaluationContext(
                root, method, pjp.getArgs(), NAME_DISCOVERER);
        ctx.setVariable("result", result);
        ctx.setVariable("error", error);
        ctx.setVariable("success", success);
        ctx.setVariable("errMsg", error == null ? null : error.getMessage());
        Map<String, Object> vars = OperationLogContext.snapshot();
        ctx.setVariable("ctx", vars);
        for (Map.Entry<String, Object> e : vars.entrySet()) {
            ctx.setVariable(e.getKey(), e.getValue());
        }
        return ctx;
    }

    /** 纯 SpEL 表达式求值（无 #{}），失败返回 null */
    public static Object eval(String expression, EvaluationContext ctx) {
        if (expression == null || expression.isBlank()) return null;
        try {
            Expression exp = CACHE.computeIfAbsent("E:" + expression, k -> PARSER.parseExpression(expression));
            return exp.getValue(ctx);
        } catch (Exception e) {
            log.debug("操作日志 SpEL 求值失败 expr={} : {}", expression, e.toString());
            return null;
        }
    }

    /** 条件表达式：空 = 通过；求值非 true 则不记录；求值异常视为通过 */
    public static boolean matchCondition(String condition, EvaluationContext ctx) {
        if (condition == null || condition.isBlank()) return true;
        try {
            Expression exp = CACHE.computeIfAbsent("C:" + condition, k -> PARSER.parseExpression(condition));
            Boolean ok = exp.getValue(ctx, Boolean.class);
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            log.debug("操作日志条件 SpEL 失败，按通过处理 expr={} : {}", condition, e.toString());
            return true;
        }
    }

    /**
     * 描述模板：含 {@code #{...}} 时按模板解析，否则若以 {@code #} 开头按纯表达式，否则原文返回。
     */
    public static String evalTemplate(String template, EvaluationContext ctx) {
        if (template == null || template.isBlank()) return template;
        try {
            if (template.contains("#{")) {
                Expression exp = CACHE.computeIfAbsent("T:" + template,
                        k -> PARSER.parseExpression(template, TEMPLATE));
                Object v = exp.getValue(ctx);
                return v == null ? template : String.valueOf(v);
            }
            if (template.startsWith("#")) {
                Object v = eval(template, ctx);
                return v == null ? template : String.valueOf(v);
            }
            return template;
        } catch (Exception e) {
            log.debug("操作日志模板 SpEL 失败，返回原文 template={} : {}", template, e.toString());
            return template;
        }
    }

    public static String toStringOrNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v);
        return s.isBlank() || "null".equals(s) ? null : s;
    }

    /** 无方法上下文时的空求值环境（仅带 ctx 变量） */
    public static EvaluationContext empty() {
        StandardEvaluationContext ctx = new StandardEvaluationContext();
        ctx.setVariable("ctx", OperationLogContext.snapshot());
        return ctx;
    }
}
