package com.kunlun.common.security.handler;

import com.kunlun.common.core.response.Result;
import com.kunlun.common.core.response.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 权限拒绝异常处理 — @PreAuthorize 不通过时返回 403 FORBIDDEN
 *
 * ⚠️ 为什么独立于 common-core 的 GlobalExceptionHandler：
 *   common-core 不依赖 spring-security，无法 import AccessDeniedException；
 *   common-security 依赖 security，在此处理 → 返回 403（而非 GlobalExceptionHandler 兜底 501 INTERNAL_ERROR）
 *
 * ⚠️ @PreAuthorize 方法级拒绝抛 AccessDeniedException（Spring Security 6 的 AuthorizationDeniedException 继承自此）
 *   是 AOP 层异常，不被 SecurityConfig.accessDeniedHandler（过滤器链层）捕获 → 需 @RestControllerAdvice 在此兜底
 *
 * ⚠️ @ExceptionHandler 类型匹配选最具体：AccessDeniedException 比 Exception 窄，
 *   故本 handler 优先于 common-core GlobalExceptionHandler 的 @ExceptionHandler(Exception.class)
 */
@Slf4j
@RestControllerAdvice
public class AccessDeniedExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e) {
        log.warn("权限拒绝: {}", e.getMessage());
        return Result.fail(ResultCode.FORBIDDEN);
    }
}
