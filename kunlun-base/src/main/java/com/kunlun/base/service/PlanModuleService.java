package com.kunlun.base.service;

import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.entity.PlanModule;
import com.kunlun.base.model.vo.PlanModuleVO;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 套餐-模块矩阵服务接口
 */
public interface PlanModuleService extends BaseService<PlanModule> {

    /** 查某套餐的模块矩阵 */
    List<PlanModuleVO> listByPlan(Long planId);

    /** 给套餐分配模块（全量替换） */
    void assignModules(Long planId, List<PlanModuleDTO> modules);
}
