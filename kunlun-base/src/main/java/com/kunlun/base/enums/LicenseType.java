package com.kunlun.base.enums;

import lombok.Getter;

/**
 * 许可证类型枚举 — 租户的付费等级
 *
 * ⚠️ 不是 IErrorCode → 是业务分类，不是错误
 */
@Getter
public enum LicenseType {

    TRIAL(0, "试用版"),
    STANDARD(1, "标准版"),
    PREMIUM(2, "高级版");

    private final int value;
    private final String desc;

    LicenseType(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
