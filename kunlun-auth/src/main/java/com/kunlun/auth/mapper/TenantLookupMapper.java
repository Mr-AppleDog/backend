package com.kunlun.auth.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 租户查询（登录用）— auth 侧直连 sys_tenant（同库）
 *
 * ⚠️ hotfix08 废弃：登录改 account 全局唯一模型后，按 tenantCode 查 tenantId 的登录路径已废弃
 *    （account 命中 tenant_user 即取 tenantId，不再需要 tenantCode→tenantId）。
 *    本 Mapper 不再被注入（UserDetailsServiceImpl.loadTenant 改按 account 查）。
 *    保留文件 + 标 @Deprecated 避免破坏其他可能的引用；确认无引用后可删（见 hotfix08 §15）。
 *
 * 历史说明（D 阶段）：
 *   @Select 裸 SQL，只查 id 一列 + 按 tenant_code 全局唯一查 → 不走规则6 QueryBuilder
 *   规则6 管"业务 Entity 条件查询"（Criteria → QueryWrapper）；此处是认证前置的轻量 id 查询，
 *   且 sys_tenant 在 IGNORE_TENANT_TABLES + 认证前无 SecurityContext（拦截器放行），直接 SQL 最简。
 *   只返回 id（不返回完整 Tenant Entity，避免 auth 依赖 base 的 Tenant 类）
 */
@Deprecated
@Mapper
public interface TenantLookupMapper {

    /** 按 tenant_code 查租户ID（sys_tenant.tenant_code 全局唯一）— hotfix08 废弃，不再被调用 */
    @Deprecated
    @Select("SELECT id FROM sys_tenant WHERE tenant_code = #{tenantCode} AND is_deleted = 0 LIMIT 1")
    Long selectIdByCode(String tenantCode);
}
