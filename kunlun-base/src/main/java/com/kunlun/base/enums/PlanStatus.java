package com.kunlun.base.enums;

import lombok.Getter;

/**
 * 套餐状态枚举 — 和 TenantStatus 同模式
 *
 * ⚠️ 不是 IErrorCode → 业务状态，不是错误码
 */
@Getter
public enum PlanStatus {

    ENABLED(0, "启用"),
    DISABLED(1, "停用");

    private final int value;
    private final String desc;

    PlanStatus(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
