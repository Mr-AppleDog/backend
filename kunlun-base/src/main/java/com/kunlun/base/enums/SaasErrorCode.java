package com.kunlun.base.enums;

import com.kunlun.common.core.response.IErrorCode;

/**
 * SaaS 模块错误码 — 1100-1199 段（CLAUDE.md 错误码分配）
 *
 * implements IErrorCode → 可被 Result.fail / BizAssert / BaseException 接受
 *
 * ⚠️ 规则3（零魔法值）：业务里所有 SaaS 相关错误都用这里的枚举，禁止裸字符串
 *
 * 段分配（2026-06-23 重排，按实际 dev 文档步骤编号）：
 *   1100-1109：租户相关（步骤19）
 *   1110-1119：套餐相关（步骤21）
 *   1120-1129：配额/QuotaCheck（步骤23）
 *   1130-1139：FeatureGate 功能开关（步骤21/23）
 *   1140-1149：组织架构（步骤25，Phase 4 通用后台）
 *   1150-1159：字典管理（步骤26）
 *   1160-1169：配置/数据权限（步骤27）
 */
public enum SaasErrorCode implements IErrorCode {

    // ===== 租户 错误码 1100-1109 =====
    TENANT_NOT_FOUND(1100, "租户不存在"),
    TENANT_CODE_EXISTS(1101, "租户编码已存在"),
    TENANT_SUSPENDED(1102, "租户已暂停"),
    TENANT_EXPIRED(1103, "租户已过期"),
    TENANT_USER_QUOTA_EXCEEDED(1104, "租户用户数已达上限"),
    TENANT_STATUS_INVALID(1105, "租户状态异常，无法操作"),
    TENANT_INIT_FAILED(1106, "租户初始化失败，请重试"),

    // ===== 套餐 错误码 1110-1119（步骤21）=====
    PLAN_NOT_FOUND(1110, "套餐不存在"),
    PLAN_CODE_EXISTS(1111, "套餐编码已存在"),
    PLAN_HAS_TENANTS(1112, "该套餐下存在租户，无法删除"),
    PLAN_STATUS_INVALID(1113, "套餐状态异常，无法操作"),
    PLAN_MODULE_DUPLICATE(1114, "套餐下该模块已存在，请勿重复添加"),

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
