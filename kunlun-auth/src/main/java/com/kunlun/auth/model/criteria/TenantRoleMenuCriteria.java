package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.TenantRoleMenu;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 租户角色-菜单关联查询条件 — 通过 QueryBuilder 构建查询
 *
 * 用法：
 *   TenantRoleMenuCriteria criteria = new TenantRoleMenuCriteria();
 *   criteria.setRoleId(1L);
 *   QueryWrapper<TenantRoleMenu> wrapper = QueryBuilder.build(criteria);
 *   tenantRoleMenuService.list(wrapper);
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class TenantRoleMenuCriteria extends BaseCriteria<TenantRoleMenu> {

    /** 角色ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long roleId;

    /** 角色ID集合匹配（IN 查询） — 批量按角色查关联菜单时用 */
    @Query(type = QueryType.IN, column = "role_id")
    private List<Long> roleIds;

    /** 菜单ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long menuId;
}
