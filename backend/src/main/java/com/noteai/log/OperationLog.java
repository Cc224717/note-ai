package com.noteai.log;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解（可选）。
 * <p>
 * 所有 {@code @RestController} 的接口都会被 {@link OperationLogAspect} 自动记录：
 * 模块名取自 Swagger {@code @Tag}，操作名取自 Swagger {@code @Operation(summary)}，
 * 类型按 HTTP 方法推断。需要覆盖这些默认值时在方法上加本注解即可。
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {
    /** 模块名；为空取 Swagger @Tag */
    String module() default "";

    /** 操作描述；为空取 Swagger @Operation.summary，再退化为方法名 */
    String action() default "";

    /** 操作类型；AUTO 表示按 HTTP 方法推断 */
    OperationType type() default OperationType.AUTO;

    /** 是否记录入参（敏感字段始终脱敏） */
    boolean recordParams() default true;

    /** 为 true 时完全不记录该接口（例如日志查询接口自身，避免“查看日志产生日志”） */
    boolean ignore() default false;
}
