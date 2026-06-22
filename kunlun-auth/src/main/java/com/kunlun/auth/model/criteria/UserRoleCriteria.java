package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户-角色关联查询条件 — 通过 QueryBuilder 构建查询
 *
 * 用法：
 *   UserRoleCriteria criteria = new UserRoleCriteria();
 *   criteria.setUserId(1L);
 *   QueryWrapper<UserRole> wrapper = QueryBuilder.build(criteria);
 *   userRoleService.list(wrapper);
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class UserRoleCriteria extends BaseCriteria<UserRole> {

    /** 用户ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long userId;

    /** 角色ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long roleId;
}
