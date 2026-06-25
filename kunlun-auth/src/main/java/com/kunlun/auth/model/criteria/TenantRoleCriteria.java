package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户角色查询条件 — 通过 QueryBuilder 构建查询
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class TenantRoleCriteria extends BaseCriteria<TenantRole> {

    /** 角色编码精确匹配 */
    @Query(type = QueryType.EQ)
    private String roleCode;

    /** 角色名称模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String roleName;

    /** 状态精确匹配 */
    @Query(type = QueryType.EQ)
    private Integer status;
}
