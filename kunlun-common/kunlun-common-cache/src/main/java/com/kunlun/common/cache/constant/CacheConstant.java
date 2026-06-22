package com.kunlun.common.cache.constant;

/**
 * 缓存常量 — Redis key 前缀 / 分隔符 / 默认过期时间
 *
 * 常量跟着职责走：
 *   这个类只放"缓存相关"的常量，不放数据库/认证/日志等其他模块的常量
 *   数据库常量 → MybatisConstant（kunlun-common-mybatis）
 *   认证常量   → SecurityConstant（kunlun-common-security）
 *
 * ⚠️ 为什么 key 要统一前缀？
 *   一个 Redis 实例可能被多个项目共用（开发环境）
 *   → 所有 key 以 "kunlun:" 开头 → 和其他项目隔离，不会冲突
 *
 * ⚠️ 租户隔离 key 格式（核心）：
 *   kunlun:tenant:100:user:1
 *   ├── kunlun:        全局前缀（和别的项目隔离）
 *   ├── tenant:100:    租户段（和别的租户隔离）
 *   └── user:1         业务 key（具体的缓存项）
 *   → 租户100的用户1 和 租户200的用户1 → key 不同 → 互不覆盖
 *
 * ⚠️ 过期时间统一用秒（和 Redis EX 参数一致）：
 *   set(key, value, expire) 内部用 TimeUnit.SECONDS
 *   → 所有方法的时间单位都是"秒"，避免调用方传错单位
 */
public final class CacheConstant {

    // ===== 全局前缀 =====

    /** 全局 key 前缀 — 所有缓存 key 都以它开头，和其他项目隔离 */
    public static final String GLOBAL_PREFIX = "kunlun";

    /** 无租户场景的 key 前缀（系统级缓存：如全局配置、字典） — kunlun:global:xxx */
    public static final String GLOBAL_KEY_PREFIX = GLOBAL_PREFIX + ":" + "global" + ":";

    /** 租户 key 前缀（租户级缓存） — kunlun:tenant:{tenantId}:xxx */
    public static final String TENANT_KEY_PREFIX = GLOBAL_PREFIX + ":" + "tenant" + ":";

    /** key 段分隔符 */
    public static final String KEY_SEPARATOR = ":";

    // ===== 默认过期时间（单位：秒） =====

    /** 默认过期时间 — 1 小时（普通业务缓存） */
    public static final long DEFAULT_EXPIRE = 3600;

    /** 永不过期 — set 时传 -1 表示不设过期（Redis 本身语义：-1 = 永久） */
    public static final long NEVER_EXPIRE = -1;

    // ===== 禁止实例化 =====

    private CacheConstant() {
    }
}
