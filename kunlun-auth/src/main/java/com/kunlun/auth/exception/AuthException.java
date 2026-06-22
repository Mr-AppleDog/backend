package com.kunlun.auth.exception;

import com.kunlun.common.core.exception.BaseException;
import com.kunlun.common.core.response.IErrorCode;

/**
 * 认证模块异常 — extends BaseException
 *
 * 用法：throw new AuthException(AuthErrorCode.TOKEN_INVALID);
 * → 被 GlobalExceptionHandler 捕获 → 转成 Result.fail(errorCode) 返回前端
 *
 * ⚠️ 业务里通常用 BizAssert（断言）抛异常，比手动 throw 更简洁
 *    → BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
 *    → 只有需要"抛特定类型"时才用 AuthException（如过滤里手动抛）
 */
public class AuthException extends BaseException {

    public AuthException(IErrorCode errorCode) {
        super(errorCode);
    }
}
