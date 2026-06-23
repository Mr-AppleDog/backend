package com.kunlun.base.model.criteria;

import com.kunlun.base.model.entity.PlanModule;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = false)
public class PlanModuleCriteria extends BaseCriteria<PlanModule> {

    /** 按套餐查矩阵 */
    @Query(type = QueryType.EQ)
    private Long planId;

    @Query(type = QueryType.EQ)
    private String moduleCode;

    @Query(type = QueryType.EQ)
    private Integer enabled;
}
