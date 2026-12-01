package com.noteai.common;

import java.lang.annotation.*;

/**
 * 包级/方法级角色授权：admin 或 student（普通用户）
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRole {
    /** 允许的角色，如 {"admin"} 或 {"student","admin"} */
    String[] value();
}
