package com.kunlun.base.enums;

import com.kunlun.common.core.response.IErrorCode;

/**
 * SaaS 模块错误码 — 1100-1199 段（CLAUDE.md 错误码分配）
 *
 * implements IErrorCode → 可被 Result.fail / BizAssert / BaseException 接受
 *
 * ⚠️ 规则3（零魔法值）：业务里所有 SaaS 相关错误都用这里的枚举，禁止裸字符串
 *
 * 1100-1109：租户相关
 * 1110-1119：组织相关（步骤20定义）
 * 1120-1129：字典相关（步骤21定义）
 * 1130-1139：配置/数据权限相关（步骤22定义）
 */
public enum SaasErrorCode implements IErrorCode {

    // ===== 租户 错误码 1100-1109 =====
    TENANT_NOT_FOUND(1100, "租户不存在"),
    TENANT_CODE_EXISTS(1101, "租户编码已存在"),
    TENANT_SUSPENDED(1102, "租户已暂停"),
    TENANT_EXPIRED(1103, "租户已过期"),
    TENANT_USER_QUOTA_EXCEEDED(1104, "租户用户数已达上限"),
    TENANT_STATUS_INVALID(1105, "租户状态异常，无法操作"),

    ;

    private final int code;
    private final String msg;

    SaasErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    @Override
    public int getCode() { return code; }

    @Override
    public String getMsg() { return msg; }
}
