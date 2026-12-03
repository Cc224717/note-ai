package com.noteai.common;

import com.noteai.log.TraceContext;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public Result<?> handleBiz(BizException e, HttpServletRequest request) {
        log.warn("业务异常 {} {} code={} msg={}", request.getMethod(), request.getRequestURI(), e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Result<?> handleIllegal(IllegalArgumentException e, HttpServletRequest request) {
        log.warn("参数/业务校验失败 {} {} msg={}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return Result.fail(e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Result<?> handleOther(Exception e, HttpServletRequest request) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String detail = root.getMessage() != null ? root.getMessage() : e.getClass().getSimpleName();

        if (e instanceof ErrorResponse) {
            // 404 / 405 / 参数缺失 / 请求体不可读等客户端错误：WARN 一行即可，无需堆栈
            log.warn("请求错误 {} {} {}: {}", request.getMethod(), request.getRequestURI(),
                    e.getClass().getSimpleName(), detail);
        } else {
            log.error("未处理异常 {} {}", request.getMethod(), request.getRequestURI(), e);
        }

        String traceId = TraceContext.currentTraceId();
        String suffix = traceId == null ? "" : "（traceId=" + traceId + "）";
        return Result.fail("服务器错误: " + detail + suffix);
    }
}
