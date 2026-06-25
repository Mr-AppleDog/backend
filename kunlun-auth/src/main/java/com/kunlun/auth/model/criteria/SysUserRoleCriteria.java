package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.SysUserRole;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台 用户-角色关联查询条件 — 同构 UserRoleCriteria，供 QueryBuilder.build() 用（规则6）
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class SysUserRoleCriteria extends BaseCriteria<SysUserRole> {

    /** 用户ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long userId;

    /** 角色ID精确匹配 */
    @Query(type = QueryType.EQ)
    private Long roleId;
}
