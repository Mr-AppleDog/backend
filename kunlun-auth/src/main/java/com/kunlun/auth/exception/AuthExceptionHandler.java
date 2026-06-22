package com.kunlun.auth.exception;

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
 * 认证模块异常处理器 — AuthException 返回 HTTP 401 状态码
 *
 * ⚠️ 为什么单独写一个 Handler 而不是改 GlobalExceptionHandler？
 *   GlobalExceptionHandler 在 kunlun-common-core 模块 → 不依赖 AuthException
 *   AuthException 在 kunlun-auth 模块 → 只在这里处理
 *   → 各模块独立 → 不破坏 core 模块的通用性
 *
 * ⚠️ @Order(Ordered.HIGHEST_PRECEDENCE)：
 *   Spring 有多个 @RestControllerAdvice 时 → 按优先级选择
 *   → AuthException extends BaseException → 两个 Handler 都能接
 *   → 优先级高的先匹配 → AuthExceptionHandler 先接 → 返回 HTTP 401
 *   → GlobalExceptionHandler 不会收到 AuthException
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class AuthExceptionHandler {

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<Result<Void>> handleAuthException(AuthException e) {
        IErrorCode errorCode = e.getErrorCode();
        int code = errorCode.getCode();

        // 1005=TOKEN_INVALID, 1006=UNAUTHORIZED → HTTP 401
        // 1043=PERMISSION_DENIED → HTTP 403
        // 其他认证异常 → HTTP 200（业务错误码在 body 里）
        HttpStatus httpStatus;
        if (code == 1005 || code == 1006) {
            httpStatus = HttpStatus.UNAUTHORIZED;
        } else if (code == 1043) {
            httpStatus = HttpStatus.FORBIDDEN;
        } else {
            httpStatus = HttpStatus.OK;
        }

        log.warn("认证异常: code={}, msg={}", code, errorCode.getMsg());
        return ResponseEntity.status(httpStatus).body(Result.fail(errorCode));
    }
}
