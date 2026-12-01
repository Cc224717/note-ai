package com.noteai.interceptor;

import com.noteai.common.BizException;
import com.noteai.common.RequireRole;
import com.noteai.common.UserContext;
import com.noteai.entity.User;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * 按管理员 / 普通用户两种操作权限对请求做授权检查
 */
@Aspect
@Component
public class RoleAuthorizeAspect {
    private static final Logger log = LoggerFactory.getLogger(RoleAuthorizeAspect.class);

    @Around("@within(com.noteai.common.RequireRole) || @annotation(com.noteai.common.RequireRole)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        MethodSignature signature = (MethodSignature) pjp.getSignature();
        Method method = signature.getMethod();
        RequireRole ann = method.getAnnotation(RequireRole.class);
        if (ann == null) {
            ann = method.getDeclaringClass().getAnnotation(RequireRole.class);
        }
        if (ann == null) {
            return pjp.proceed();
        }

        User user = UserContext.get();
        String role = user == null ? null : user.getRole();
        boolean ok = role != null && Arrays.asList(ann.value()).contains(role);
        if (!ok) {
            log.warn("权限拒绝 method={} need={} actual={}",
                    method.getName(), Arrays.toString(ann.value()), role);
            throw new BizException(403, "无权限：需要角色 " + Arrays.toString(ann.value()));
        }
        return pjp.proceed();
    }
}
