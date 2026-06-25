package com.kunlun.common.mybatis.constant;

import java.util.Set;

/**
 * 数据库级常量 — 数据库字段名、分页默认值、超级租户ID
 *
 * 常量跟着职责走：
 *   这个类只放"数据库相关"的常量，不放认证/缓存/日志等其他模块的常量
 *   认证常量 → SecurityConstant（kunlun-common-security）
 *   缓存常量 → CacheConstant（kunlun-common-cache）
 *
 * ⚠️ 字段名常量的值必须和数据库列名完全一致（下划线命名）
 *   MyBatis-Plus 默认驼峰转下划线：Java tenantId → DB tenant_id
 *   所以这些常量的值就是下划线形式，和数据库列名对应
 */
public final class MybatisConstant {

    // ===== 数据库字段名（下划线形式，和DB列名一致） =====

    /** 租户ID字段名 — 租户拦截器用这个值拼接 WHERE tenant_id = ? */
    public static final String TENANT_ID_FIELD = "tenant_id";

    /** 逻辑删除标记字段名 — 查询时自动拼接 WHERE is_deleted = 0 */
    public static final String DELETE_FLAG_FIELD = "is_deleted";

    /** 创建人ID字段名 — 审计查询用 WHERE create_by = ? */
    public static final String CREATE_BY_FIELD = "create_by";

    /** 更新人ID字段名 — 审计查询用 WHERE update_by = ? */
    public static final String UPDATE_BY_FIELD = "update_by";

    /** 父节点ID字段名 — 树形查询用 WHERE parent_id = ? */
    public static final String PARENT_ID_FIELD = "parent_id";

    /** 祖先路径字段名 — 树形查询用 LIKE '0,100,%' */
    public static final String ANCESTORS_FIELD = "ancestors";

    // ===== 租户忽略表（平台级表集合） =====

    /**
     * 平台级表集合 — 这些表的数据对所有租户共享（套餐、租户表本身等）
     * TenantLineHandlerImpl.ignoreTable() 用 contains 判断 → 命中则不拼 WHERE tenant_id=?
     *
     * ⚠️ 2026-06-23 步骤21 升级：从单值 IGNORE_TENANT_TABLE(String) 改为集合 IGNORE_TENANT_TABLES(Set)
     *   原因：平台级表增多（sys_tenant → 加 sys_plan / sys_plan_module）
     */
    public static final Set<String> IGNORE_TENANT_TABLES = Set.of(
            "sys_tenant",        // 租户表本身（定义 tenant_id 的表）
            "sys_plan",           // 套餐定义（平台级，所有租户共享）
            "sys_plan_module",    // 套餐-模块矩阵（平台级）
            "sys_user",           // A-2：平台用户表（无 tenant_id 列），防租户用户查询时拼 WHERE tenant_id 报错
            "sys_role",           // B：平台角色表（无 tenant_id）
            "sys_user_role",      // B：平台 用户-角色关联（无 tenant_id）
            "sys_role_menu"       // B：平台 角色-菜单关联（无 tenant_id）
    );

    // ===== HTTP Header（租户相关） =====

    /** 租户ID请求头 — Feign拦截器传播租户上下文用 */
    public static final String HEADER_TENANT_ID = "X-Tenant-Id";

    // ===== 超级租户 =====

    /** 超级租户ID — 值为0，代表平台管理员，不受租户隔离限制 */
    public static final Long SUPER_TENANT_ID = 0L;

    // ===== 树形结构根标识 =====

    /** 根节点ID — 值为0，代表树形结构的顶级节点（没有父节点） */
    public static final Long ROOT_PARENT_ID = 0L;

    /** 祖先路径根标识 — 顶级节点的ancestors为"0" */
    public static final String ROOT_ANCESTORS = "0";

    // ===== 分页默认值 =====

    /** 默认页码 — 从1开始（不是0） */
    public static final int DEFAULT_PAGE_NUM = 1;

    /** 默认每页条数 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    // ===== 禁止实例化 =====

    private MybatisConstant() {
    }
}
