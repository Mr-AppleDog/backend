package com.kunlun.auth.constant;

/**
 * 认证模块常量 — 登录安全相关配置
 *
 * 常量跟着模块走（CLAUDE.md 规则5）：
 *   认证相关的常量放这里，不放 SecurityConstant（共享库）也不放 CacheConstant（缓存库）
 *
 * ⚠️ 为什么不做成 application.yml 配置？
 *   当前阶段简单 → 用常量 → 改阈值需要改代码重新发布
 *   未来阶段 → 可以改成 @Value 从配置文件读取 → 但现在不需要过度设计
 */
public final class AuthConstant {

    // ===== 登录防暴力破解 =====

    /** 登录失败最大次数 — 连续失败5次后锁定 */
    public static final int LOGIN_FAIL_MAX_COUNT = 5;

    /** 账号锁定时长（秒） — 锁定30分钟 */
    public static final long LOGIN_LOCK_SECONDS = 1800;

    /** 登录失败计数器 Redis key 前缀 — login:fail:{username} */
    public static final String LOGIN_FAIL_KEY_PREFIX = "login:fail:";

    // ===== 禁止实例化 =====

    private AuthConstant() {
    }
}
