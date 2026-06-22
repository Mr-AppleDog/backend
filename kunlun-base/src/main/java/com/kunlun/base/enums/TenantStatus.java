package com.kunlun.base.enums;

import lombok.Getter;

/**
 * 租户状态枚举
 *
 * ⚠️ 不是 IErrorCode → 这是业务状态，不是错误码
 * ⚠️ 和 OperationType 同级别 → 描述业务含义，不描述错误
 */
@Getter
public enum TenantStatus {

    NORMAL(0, "正常"),
    SUSPENDED(1, "暂停"),
    EXPIRED(2, "已过期");

    private final int value;
    private final String desc;

    TenantStatus(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
