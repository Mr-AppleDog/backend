package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台角色查询条件 — 同构 RoleCriteria，供 QueryBuilder.build() 单一入口用（规则6）
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class SysRoleCriteria extends BaseCriteria<SysRole> {

    /** 角色编码精确匹配（创建时唯一性校验用） */
    @Query(type = QueryType.EQ)
    private String roleCode;

    /** 角色名称模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String roleName;

    /** 状态精确匹配 */
    @Query(type = QueryType.EQ)
    private Integer status;
}
