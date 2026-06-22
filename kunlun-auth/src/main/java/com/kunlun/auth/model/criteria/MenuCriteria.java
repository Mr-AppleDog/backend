package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.Menu;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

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
}
