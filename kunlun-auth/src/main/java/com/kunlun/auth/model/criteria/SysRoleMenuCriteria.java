package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.SysRoleMenu;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 平台 角色-菜单关联查询条件 — 同构 RoleMenuCriteria，供 QueryBuilder.build() 用（规则6）
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class SysRoleMenuCriteria extends BaseCriteria<SysRoleMenu> {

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
