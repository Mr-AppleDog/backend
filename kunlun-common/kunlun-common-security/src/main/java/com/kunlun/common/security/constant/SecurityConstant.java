package com.kunlun.common.security.constant;

/**
 * 安全常量 — HTTP Header名、Token前缀、JWT配置键名
 *
 * 常量跟着职责走：
 *   这个类只放"认证安全"相关的常量
 *   租户ID Header → MybatisConstant.HEADER_TENANT_ID（kunlun-common-mybatis，租户归属数据隔离职责）
 *   数据库常量 → MybatisConstant（kunlun-common-mybatis）
 *   缓存常量 → CacheConstant（kunlun-common-cache）
 *
 * ⚠️ Header常量的值必须和HTTP Header名完全一致（标准命名）
 *   Authorization → HTTP标准Header名，不能改
 *   X-User-Id → 自定义Header名，内部服务间传递用户信息
 */
public final class SecurityConstant {

    // ===== HTTP Header名 =====

    /** Authorization Header — 前端传JWT Token的Header */
    public static final String HEADER_AUTHORIZATION = "Authorization";

    /** X-User-Id Header — 内部服务间传递用户ID（Feign拦截器用） */
    public static final String HEADER_USER_ID = "X-User-Id";

    /** X-User-Name Header — 内部服务间传递用户姓名（Feign拦截器用） */
    public static final String HEADER_USER_NAME = "X-User-Name";

    // ===== Token前缀 =====

    /** Token前缀 — Bearer + 空格，前端传Token时必须带这个前缀 */
    public static final String TOKEN_PREFIX = "Bearer ";

    /** Token前缀长度 — 截取Token时用：token.substring(TOKEN_PREFIX_LENGTH) */
    public static final int TOKEN_PREFIX_LENGTH = TOKEN_PREFIX.length();

    // ===== JWT配置键名（对应application.yml中的配置项） =====

    /** JWT密钥配置键名 — @Value("${jwt.secret}") 用 */
    public static final String JWT_SECRET_KEY = "jwt.secret";

    /** JWT过期时间配置键名 — @Value("${jwt.expire-seconds}") 用 */
    public static final String JWT_EXPIRE_KEY = "jwt.expire-seconds";

    // ===== JWT Claims键名（Token里存的自定义字段名） =====

    /** 用户ID在JWT中的键名 → token.claims.get("userId") */
    public static final String CLAIM_USER_ID = "userId";

    /** 用户姓名在JWT中的键名 → token.claims.get("userName") */
    public static final String CLAIM_USER_NAME = "userName";

    /** 租户ID在JWT中的键名 → token.claims.get("tenantId") */
    public static final String CLAIM_TENANT_ID = "tenantId";

    // ===== 三 realm 扩展 Claims（三 realm 权限地基） =====

    /** 用户域在JWT中的键名 → token.claims.get("realm") → platform/tenant/user */
    public static final String CLAIM_REALM = "realm";

    /** 主角色码在JWT中的键名 → token.claims.get("userType") → super_admin/tenant_admin */
    public static final String CLAIM_USER_TYPE = "userType";

    /** 权限码列表在JWT中的键名 → token.claims.get("permissions") → List<String>，请求级 @perm.has 用 */
    public static final String CLAIM_PERMISSIONS = "permissions";

    // ===== 禁止实例化 =====

    private SecurityConstant() {
    }
}
