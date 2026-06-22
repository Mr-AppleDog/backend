package com.kunlun.auth.enums;

import com.kunlun.common.core.response.IErrorCode;

/**
 * 认证模块错误码 — 1000-1099 段（CLAUDE.md 错误码分配）
 *
 * implements IErrorCode → 可被 Result.fail / BizAssert / BaseException 接受
 *   （和通用 ResultCode 一样接入统一异常体系）
 *
 * ⚠️ 规则3（零魔法值）：业务里所有认证相关错误都用这里的枚举，禁止裸字符串
 */
public enum AuthErrorCode implements IErrorCode {

    USER_NOT_FOUND(1001, "用户不存在"),
    USERNAME_EXISTS(1002, "用户名已存在"),
    USERNAME_OR_PASSWORD_WRONG(1003, "用户名或密码错误"),
    ACCOUNT_DISABLED(1004, "账号已禁用"),
    TOKEN_INVALID(1005, "Token 无效或已过期"),
    UNAUTHORIZED(1006, "未登录或登录已失效");

    private final int code;
    private final String msg;

    AuthErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMsg() {
        return msg;
    }
}
