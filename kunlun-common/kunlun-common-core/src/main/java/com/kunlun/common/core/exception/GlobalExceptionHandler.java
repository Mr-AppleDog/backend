package com.kunlun.common.core.exception;

import com.kunlun.common.core.response.IErrorCode;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.core.response.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常拦截器 — 异常自动转成 Result 返回前端
 *
 * 拦截顺序：
 *   1. BaseException → 转成 Result.fail(errorCode)
 *   2. 其他异常 → 转成 Result.fail(ResultCode.INTERNAL_ERROR)
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BaseException.class)
    public Result<Void> handleBaseException(BaseException e) {
        IErrorCode errorCode = e.getErrorCode();
        log.warn("业务异常: code={}, msg={}", errorCode.getCode(), errorCode.getMsg());
        return Result.fail(errorCode);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常: ", e);
        return Result.fail(ResultCode.INTERNAL_ERROR);
    }
}
