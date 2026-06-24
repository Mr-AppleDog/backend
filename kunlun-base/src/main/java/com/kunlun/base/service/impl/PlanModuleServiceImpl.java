package com.kunlun.base.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.base.converter.PlanModuleConverter;
import com.kunlun.base.mapper.PlanModuleMapper;
import com.kunlun.base.model.criteria.PlanModuleCriteria;
import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.entity.PlanModule;
import com.kunlun.base.model.vo.PlanModuleVO;
import com.kunlun.base.service.PlanModuleService;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 套餐-模块矩阵服务实现
 *
 * ⚠️ sys_plan_module 是 IGNORE_TENANT_TABLES 之一 → 不受租户隔离
 */
@Service
@RequiredArgsConstructor
public class PlanModuleServiceImpl extends BaseServiceImpl<PlanModuleMapper, PlanModule> implements PlanModuleService {

    @Override
    public BaseConverter<?, PlanModule> getConverter() {
        return PlanModuleConverter.INSTANCE;
    }

    @Override
    public List<PlanModuleVO> listByPlan(Long planId) {
        PlanModuleCriteria criteria = new PlanModuleCriteria();
        criteria.setPlanId(planId);
        List<PlanModule> list = list(QueryBuilder.build(criteria));
        return PlanModuleConverter.INSTANCE.toVO(list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignModules(Long planId, List<PlanModuleDTO> modules) {
        // 全量替换：先删旧矩阵，再批量插新
        PlanModuleCriteria c = new PlanModuleCriteria();
        c.setPlanId(planId);
        remove(QueryBuilder.build(c));

        if (CollUtil.isEmpty(modules)) {
            return;
        }

        List<PlanModule> entities = PlanModuleConverter.INSTANCE.toEntity(modules);
        for (PlanModule m : entities) {
            m.setPlanId(planId);
            // enabled 默认1（包含）
            if (m.getEnabled() == null) {
                m.setEnabled(1);
            }
        }
        saveBatch(entities);
    }
}
