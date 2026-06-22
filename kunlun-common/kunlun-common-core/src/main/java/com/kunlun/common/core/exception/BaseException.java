package com.kunlun.common.core.exception;

import com.kunlun.common.core.response.IErrorCode;
import lombok.Getter;

/**
 * 业务异常基类 — 只接受 IErrorCode，零魔法值
 *
 * 用法：
 *   throw new BaseException(ResultCode.NOT_FOUND)
 *   throw new BaseException(AuthErrorCode.USER_NOT_FOUND)
 *
 * 各模块继承 BaseException 定义自己的异常：
 *   AuthException extends BaseException ← kunlun-auth
 *   SaasException extends BaseException ← kunlun-base
 */
@Getter
public class BaseException extends RuntimeException {

    /** 错误码枚举 — 异常和Result共用同一套码 */
    private final IErrorCode errorCode;

    /** 构造 — 只接受 IErrorCode，不接受裸字符串 */
    public BaseException(IErrorCode errorCode) {
        super(errorCode.getMsg());
        this.errorCode = errorCode;
    }
}
