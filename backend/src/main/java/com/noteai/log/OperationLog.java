package com.noteai.log;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解。
 * <p>
 * 设计参考开源模块：
 * <ul>
 *   <li>RuoYi {@code @Log}：模块 / 业务类型 / 是否保存入参与出参 / 排除字段</li>
 *   <li>operate-log {@code @OperateLog}：SpEL 业务 ID / 条件 / 描述模板 / recordOn</li>
 *   <li>easy-log：运行时 {@link OperationLogContext} 注入变量</li>
 * </ul>
 * 未标注时也会被 {@link OperationLogAspect} 自动记录（模块取自 Swagger {@code @Tag}，
 * 操作取自 {@code @Operation(summary)}，类型按 HTTP 方法推断）。需要覆盖默认值或
 * 使用 SpEL / 忽略接口时再加本注解。
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {
    /** 模块名；为空取 Swagger @Tag */
    String module() default "";

    /**
     * 操作描述；为空取 Swagger @Operation.summary，再退化为方法名。
     * 支持 SpEL 模板，例如 {@code "保存笔记 #{#body['title']}"}。
     */
    String action() default "";

    /** 操作类型；AUTO 表示按 HTTP 方法推断 */
    OperationType type() default OperationType.AUTO;

    /**
     * 业务对象 ID（纯 SpEL，无 #{}），如 {@code "#id"}、{@code "#body['id']"}、
     * {@code "#result.data.id"}。为空时回退到路径参数 / {@link OperationLogContext}。
     */
    String businessId() default "";

    /**
     * 记录条件（纯 SpEL 布尔表达式）；为空或求值非 true 时不记录。
     * 例如 {@code "#success"}、{@code "#costTime > 1000"}（需配合上下文）。
     */
    String condition() default "";

    /** 记录时机：总是 / 仅成功 / 仅失败；与 condition 取交集 */
    RecordOn recordOn() default RecordOn.ALWAYS;

    /** 是否记录入参（敏感字段始终脱敏） */
    boolean recordParams() default true;

    /**
     * 是否把返回值序列化进结果摘要（对齐 RuoYi isSaveResponseData）。
     * 默认 false，仅保留轻量摘要，避免大对象入库。
     */
    boolean recordResult() default false;

    /** 入参中需要排除的参数名（对齐 RuoYi excludeParamNames） */
    String[] excludeParamNames() default {};

    /** 为 true 时完全不记录该接口（例如日志查询接口自身） */
    boolean ignore() default false;
}
