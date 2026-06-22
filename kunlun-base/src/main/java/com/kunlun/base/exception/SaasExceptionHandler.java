package com.kunlun.base.exception;

import com.kunlun.common.core.response.IErrorCode;
import com.kunlun.common.core.response.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * SaaS 模块异常处理器 — 和 AuthExceptionHandler 同模式
 *
 * ⚠️ @Order(Ordered.HIGHEST_PRECEDENCE)：
 *   SaasException extends BaseException → 两个 Handler 都能接
 *   → 优先级高的先匹配 → SaasExceptionHandler 先接
 *   → GlobalExceptionHandler 不会收到 SaasException
 *
 * ⚠️ HTTP 状态码映射：
 *   TENANT_SUSPENDED(1102) / TENANT_EXPIRED(1103) → HTTP 403 FORBIDDEN
 *   → 租户暂停/过期 → 请求被拒绝 → HTTP 语义是"禁止"
 *   → 其他 SaaS 异常 → HTTP 200 OK（业务错误码在 body 里）
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class SaasExceptionHandler {

    @ExceptionHandler(SaasException.class)
    public ResponseEntity<Result<Void>> handleSaasException(SaasException e) {
        IErrorCode errorCode = e.getErrorCode();
        int code = errorCode.getCode();

        // 1102=TENANT_SUSPENDED, 1103=TENANT_EXPIRED → HTTP 403
        // 其他 SaaS 异常 → HTTP 200（业务错误码在 body 里）
        HttpStatus httpStatus;
        if (code == 1102 || code == 1103) {
            httpStatus = HttpStatus.FORBIDDEN;
        } else {
            httpStatus = HttpStatus.OK;
        }

        log.warn("SaaS异常: code={}, msg={}", code, errorCode.getMsg());
        return ResponseEntity.status(httpStatus).body(Result.fail(errorCode));
    }
}
