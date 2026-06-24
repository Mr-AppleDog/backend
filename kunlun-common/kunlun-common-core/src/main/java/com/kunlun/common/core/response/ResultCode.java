package com.kunlun.common.core.response;

import lombok.Getter;

/**
 * 错误码枚举 — 只定义错误码，不包括成功码(200)
 *
 * ⚠️ 为什么删掉 SUCCESS(200)？
 *   IErrorCode 是"错误码接口"，SUCCESS 是成功码，语义不同
 *   成功永远是 200，不会变化，Result.success() 直接硬编码即可
 *   枚举只管错误 → 错误码很多需要枚举管理，成功码只有一个200
 *
 * 本枚举只定义通用错误码（HTTP级别 + 通用业务级别）
 * 各模块的业务错误码在各自模块中单独定义：
 *   AuthErrorCode（kunlun-auth） → 1000-1099段
 *   SaasErrorCode（kunlun-base） → 1100-1199段
 *   PlatformErrorCode（kunlun-platform） → 1200-1299段
 */
@Getter
public enum ResultCode implements IErrorCode {

    // ===== 客户端错误 4xx =====
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或Token已过期"),
    FORBIDDEN(403, "无操作权限"),
    NOT_FOUND(404, "请求资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不允许"),

    // ===== 服务端错误 5xx =====
    FAIL(500, "操作失败"),
    INTERNAL_ERROR(501, "服务器出错了请联系管理员"),
    SERVICE_UNAVAILABLE(503, "服务暂不可用"),

    // ===== 通用业务错误 6xx =====
    PARAM_VALID_ERROR(600, "参数校验失败"),
    REPEAT_REQUEST(601, "重复请求"),
    TOO_MANY_REQUESTS(602, "请求过于频繁"),

    ;

    private final int code;
    private final String msg;

    ResultCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}
