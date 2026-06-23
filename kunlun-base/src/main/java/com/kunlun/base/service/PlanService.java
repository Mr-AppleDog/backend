package com.kunlun.base.service;

import com.kunlun.base.model.criteria.PlanCriteria;
import com.kunlun.base.model.dto.PlanCreateDTO;
import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.dto.PlanUpdateDTO;
import com.kunlun.base.model.entity.Plan;
import com.kunlun.base.model.vo.PlanVO;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 套餐服务接口
 */
public interface PlanService extends BaseService<Plan> {

    Long createPlan(PlanCreateDTO dto);

    void updatePlan(PlanUpdateDTO dto);

    void deletePlan(Long id);

    /** 套餐详情（含模块矩阵） */
    PlanVO getPlanDetail(Long id);

    PageResult<PlanVO> listPlans(PlanCriteria criteria, int pageNum, int pageSize);

    /** 给套餐分配模块（功能矩阵全量替换）— 委托 PlanModuleService */
    void assignModules(Long planId, List<PlanModuleDTO> modules);
}
