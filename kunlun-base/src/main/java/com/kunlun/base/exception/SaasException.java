package com.kunlun.base.exception;

import com.kunlun.common.core.exception.BaseException;
import com.kunlun.common.core.response.IErrorCode;

/**
 * SaaS 模块异常 — extends BaseException
 *
 * 用法：throw new SaasException(SaasErrorCode.TENANT_NOT_FOUND);
 * → 被 SaasExceptionHandler 捕获 → 转成 Result.fail(errorCode) 返回前端
 *
 * ⚠️ 业务里通常用 BizAssert（断言），比手动 throw 更简洁
 *    → BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);
 *    → 只有需要"抛特定类型"时才用 SaasException
 */
public class SaasException extends BaseException {

    public SaasException(IErrorCode errorCode) {
        super(errorCode);
    }
}
