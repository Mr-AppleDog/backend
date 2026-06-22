package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.Menu;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 菜单查询条件 — 通过 QueryBuilder 构建查询
 */
@Data
@EqualsAndHashCode(callSuper = false)
@QueryOrder(column = "sort", desc = false)
public class MenuCriteria extends BaseCriteria<Menu> {

    /** 菜单编码精确匹配 */
    @Query(type = QueryType.EQ)
    private String menuCode;

    /** 菜单类型精确匹配（0=目录 1=菜单 2=按钮） */
    @Query(type = QueryType.EQ)
    private Integer menuType;

    /** 状态精确匹配 */
    @Query(type = QueryType.EQ)
    private Integer status;

    /** 菜单名称模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String menuName;

    /** 菜单ID集合匹配（IN 查询） — 按角色关联的菜单ID批量查菜单时用 */
    @Query(type = QueryType.IN, column = "id")
    private List<Long> ids;

    /** 是否只查 permission 非空的记录（值为 true 时拼 permission IS NOT NULL） */
    @Query(type = QueryType.IS_NOT_NULL, column = "permission")
    private Boolean hasPermission;
}
