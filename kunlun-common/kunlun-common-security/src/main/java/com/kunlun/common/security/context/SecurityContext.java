package com.kunlun.common.security.context;

/**
 * 用户上下文 — ThreadLocal 存储当前登录用户信息
 *
 * 作用：
 *   每个请求进来 → 认证过滤器解析JWT → 把 userId/userName/tenantId 存到 ThreadLocal
 *   业务代码随时可以取 → SecurityContext.getUserId()
 *   AutoFillMetaObjectHandler 取 → SecurityContext.getUserId() → 填充 createBy/updateBy
 *   TenantInterceptor 取 → SecurityContext.getTenantId() → 拼接 WHERE tenant_id = ?
 *   请求结束 → 过滤器清除 ThreadLocal → 防止线程复用导致的数据泄漏
 *
 * ⚠️ ThreadLocal 原理：
 *   每个线程有自己的 ThreadLocalMap → 不同请求在不同线程 → 数据隔离
 *   Tomcat 每个请求用一个线程 → 每个请求有独立的 SecurityContext
 *   → 用户A的请求不会读到用户B的信息
 *
 * ⚠️ 必须在请求结束后调用 clear()：
 *   Tomcat 用线程池 → 线程会被复用 → 下一个请求可能拿到上一个请求的 SecurityContext
 *   → 在 Filter 的 finally 块里调用 SecurityContext.clear()
 *   → 防止线程复用导致的数据泄漏
 *
 * 用法：
 *   // 设置（认证过滤器中）
 *   SecurityContext.set(userId, userName, tenantId);
 *
 *   // 获取（业务代码 / Handler / 拦截器中）
 *   Long userId = SecurityContext.getUserId();
 *   String userName = SecurityContext.getUserName();
 *   Long tenantId = SecurityContext.getTenantId();
 *
 *   // 清除（过滤器 finally 块中）
 *   SecurityContext.clear();
 */
public class SecurityContext {

    private static final InheritableThreadLocal<Long> USER_ID = new InheritableThreadLocal<>();
    private static final InheritableThreadLocal<String> USER_NAME = new InheritableThreadLocal<>();
    private static final InheritableThreadLocal<Long> TENANT_ID = new InheritableThreadLocal<>();

    // ===== 设置（认证过滤器调用） =====

    /**
     * 设置当前用户信息 — 认证过滤器解析JWT后调用
     *
     * @param userId    当前登录用户ID
     * @param userName  当前登录用户姓名
     * @param tenantId  当前登录用户所属租户ID
     */
    public static void set(Long userId, String userName, Long tenantId) {
        USER_ID.set(userId);
        USER_NAME.set(userName);
        TENANT_ID.set(tenantId);
    }

    // ===== 获取（业务代码 / Handler / 拦截器调用） =====

    /** 获取当前登录用户ID — AutoFillHandler填充createBy/updateBy用 */
    public static Long getUserId() {
        return USER_ID.get();
    }

    /** 获取当前登录用户姓名 — AutoFillHandler填充createByName/updateByName用 */
    public static String getUserName() {
        return USER_NAME.get();
    }

    /** 获取当前租户ID — TenantInterceptor拼接WHERE tenant_id = ?用 */
    public static Long getTenantId() {
        return TENANT_ID.get();
    }

    // ===== 清除（过滤器 finally 块调用） =====

    /**
     * 清除当前线程的用户信息 — 必须在请求结束后调用
     *
     * 为什么必须清除？
     *   Tomcat线程池 → 线程会被复用 → 下一个请求可能读到上一个请求的SecurityContext
     *   → 数据泄漏：用户A的请求可能显示用户B的信息
     *   → 在Filter的finally块里调用clear() → 安全
     */
    public static void clear() {
        USER_ID.remove();
        USER_NAME.remove();
        TENANT_ID.remove();
    }
}
