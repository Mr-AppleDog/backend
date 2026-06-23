package com.kunlun.base.constant;

/**
 * base 模块常量 — SaaS 核心相关配置
 *
 * 常量跟着模块走（CLAUDE.md 规则5）：
 *   租户/组织/字典相关的常量放这里
 *   不放 SecurityConstant（认证库）也不放 MybatisConstant（数据库库）
 */
public final class BaseConstant {

    // ===== 租户 =====

    /** 超级租户名称 — 平台管理租户 */
    public static final String SUPER_TENANT_NAME = "平台管理";

    /** 超级租户编码 — 全局唯一 */
    public static final String SUPER_TENANT_CODE = "PLATFORM";

    /** 默认租户用户配额 */
    public static final int DEFAULT_MAX_USERS = 100;

    /** 默认组织层级深度 — 学校→院系→班级 = 3层 */
    public static final int DEFAULT_MAX_ORG_DEPTH = 3;

    /** 试用许可证默认天数 */
    public static final int TRIAL_DAYS = 30;

    // ===== 套餐（步骤21）=====

    /** 默认套餐时长天数 — 标准版默认365天（试用版由 licenseType 单独走 TRIAL_DAYS） */
    public static final int DEFAULT_PLAN_DURATION_DAYS = 365;

    /** 默认存储配额（MB）— 标准版 */
    public static final int DEFAULT_MAX_STORAGE_MB = 10240;

    // ===== 禁止实例化 =====

    private BaseConstant() {
    }
}
