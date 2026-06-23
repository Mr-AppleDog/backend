package com.kunlun.base.model.criteria;

import com.kunlun.base.model.entity.Plan;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 套餐查询条件 — sys_plan 是平台级表 → 查询不受租户隔离
 */
@Data
@EqualsAndHashCode(callSuper = false)
@QueryOrder(column = "sort", desc = false)
@QueryOrder(column = "create_time", desc = true)
public class PlanCriteria extends BaseCriteria<Plan> {

    @Query(type = QueryType.LIKE)
    private String planName;

    @Query(type = QueryType.EQ)
    private String planCode;

    @Query(type = QueryType.EQ)
    private Integer planType;

    @Query(type = QueryType.EQ)
    private Integer status;
}
