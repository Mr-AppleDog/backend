package com.kunlun.common.core.response;

/**
 * 错误码接口 — 所有错误码枚举的统一契约
 *
 * 作用：
 *   让 ResultCode、AuthErrorCode、SaasErrorCode 等不同枚举
 *   都能被 BizAssert / BaseException / Result / GlobalExceptionHandler 统一使用
 *
 * 设计原因：
 *   如果 BizAssert 只接受 ResultCode → 认证模块的 AuthErrorCode 就不能用
 *   如果 BizAssert 写多套方法 → 代码重复，维护麻烦
 *   用接口统一 → 所有枚举只要实现 IErrorCode 就能接入整个体系
 *
 * ⚠️ 注意：IErrorCode 只定义错误码，不包括成功码(200)
 *   成功码永远固定是 200，不需要枚举，Result.success() 直接硬编码
 *
 * 用法示例：
 *   // 通用错误码
 *   BizAssert.notNull(obj, ResultCode.NOT_FOUND)
 *
 *   // 认证模块错误码（以后在 kunlun-auth 中定义 AuthErrorCode）
 *   BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND)
 *
 *   // 两种枚举都能用，因为都实现了 IErrorCode
 */
public interface IErrorCode {

    /** 数字码 — JSON序列化输出数字，前端判断用 */
    int getCode();

    /** 默认消息 — 不允许裸字符串，消息必须来自枚举或常量定义 */
    String getMsg();
}
