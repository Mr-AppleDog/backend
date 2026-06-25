package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.TenantUserRole;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户用户-角色关联查询条件 — 通过 QueryBuilder 构建查询
 *
 * 用法：
 *   TenantUserRoleCriteria criteria = new TenantUserRoleCriteria();
 *   criteria.setUserId(1L);
 *   QueryWrapper<TenantUserRole> wrapper = QueryBuilder.build(criteria);
 *   tenantUserRoleService.list(wrapper);
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class TenantUserRoleCriteria extends BaseCriteria<TenantUserRole> {

    /** 用户ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long userId;

    /** 角色ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long roleId;
}
