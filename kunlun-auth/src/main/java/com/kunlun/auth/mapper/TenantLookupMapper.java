package com.kunlun.auth.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 租户查询（登录用）— auth 侧直连 sys_tenant（同库）
 *
 * ⚠️ @Select 裸 SQL，只查 id 一列 + 按 tenant_code 全局唯一查 → 不走规则6 QueryBuilder
 *    规则6 管"业务 Entity 条件查询"（Criteria → QueryWrapper）；此处是认证前置的轻量 id 查询，
 *    且 sys_tenant 在 IGNORE_TENANT_TABLES + 认证前无 SecurityContext（拦截器放行），直接 SQL 最简。
 *    若团队要求严格规则6，可改为建轻量 TenantLookupCriteria（仅 tenantCode 字段）+ QueryBuilder，
 *    但 auth 不依赖 base 的 Tenant Entity，@Select 更解耦（只返 id，不返 Entity）。
 * ⚠️ 只返回 id（不返回完整 Tenant Entity，避免 auth 依赖 base 的 Tenant 类）
 */
@Mapper
public interface TenantLookupMapper {

    /** 按 tenant_code 查租户ID（sys_tenant.tenant_code 全局唯一） */
    @Select("SELECT id FROM sys_tenant WHERE tenant_code = #{tenantCode} AND is_deleted = 0 LIMIT 1")
    Long selectIdByCode(String tenantCode);
}
