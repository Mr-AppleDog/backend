package com.kunlun.base.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.base.constant.BaseConstant;
import com.kunlun.base.converter.PlanConverter;
import com.kunlun.base.enums.LicenseType;
import com.kunlun.base.enums.PlanStatus;
import com.kunlun.base.enums.SaasErrorCode;
import com.kunlun.base.mapper.PlanMapper;
import com.kunlun.base.model.criteria.PlanCriteria;
import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.PlanCreateDTO;
import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.dto.PlanUpdateDTO;
import com.kunlun.base.model.entity.Plan;
import com.kunlun.base.model.vo.PlanVO;
import com.kunlun.base.service.PlanModuleService;
import com.kunlun.base.service.PlanService;
import com.kunlun.base.service.TenantService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 套餐服务实现
 *
 * ⚠️ sys_plan 是 IGNORE_TENANT_TABLES 之一 → 所有查询不受租户隔离 → 平台管理员看全部
 * ⚠️ 依赖 TenantService 校验"套餐下有无租户"→ 用 @Lazy 避免循环依赖
 *    （TenantServiceImpl 反向依赖 PlanService 做开通时继承套餐）
 * ⚠️ @Lazy 靠 backend/lombok.config 的 copyableAnnotations 拷贝到构造器参数才生效
 */
@Service
@RequiredArgsConstructor
public class PlanServiceImpl extends BaseServiceImpl<PlanMapper, Plan> implements PlanService {

    private final PlanModuleService planModuleService;

    @Lazy
    private final TenantService tenantService;

    @Override
    public Long createPlan(PlanCreateDTO dto) {
        // 套餐编码全局唯一
        PlanCriteria criteria = new PlanCriteria();
        criteria.setPlanCode(dto.getPlanCode());
        BizAssert.isNull(getOne(QueryBuilder.build(criteria)), SaasErrorCode.PLAN_CODE_EXISTS);

        Plan plan = PlanConverter.INSTANCE.toEntity(dto);
        plan.setPlanType(ObjectUtil.isNull(dto.getPlanType()) ? LicenseType.TRIAL.getValue() : dto.getPlanType());
        plan.setStatus(PlanStatus.ENABLED.getValue());
        if (ObjectUtil.isNull(plan.getDurationDays())) {
            plan.setDurationDays(BaseConstant.DEFAULT_PLAN_DURATION_DAYS);
        }
        if (ObjectUtil.isNull(plan.getMaxStorageMb())) {
            plan.setMaxStorageMb(BaseConstant.DEFAULT_MAX_STORAGE_MB);
        }
        save(plan);
        return plan.getId();
    }

    @Override
    public void updatePlan(PlanUpdateDTO dto) {
        Plan plan = getById(dto.getId());
        BizAssert.notNull(plan, SaasErrorCode.PLAN_NOT_FOUND);
        PlanConverter.INSTANCE.toUpdateEntity(dto, plan);
        updateById(plan);
    }

    @Override
    public void deletePlan(Long id) {
        Plan plan = getById(id);
        BizAssert.notNull(plan, SaasErrorCode.PLAN_NOT_FOUND);

        // ⚠️ 套餐下有租户引用 → 不允许删除（避免悬挂引用）
        // 查 sys_tenant 中 plan_id = id 的租户数（sys_tenant 也是平台级表，不受隔离）
        // 用 count 而非 getOne — 一个套餐可能被多个租户引用，getOne 命中多条会抛 TooManyResultsException
        TenantCriteria tc = new TenantCriteria();
        tc.setPlanId(id);
        long refCount = tenantService.count(QueryBuilder.build(tc));
        BizAssert.isTrue(refCount == 0, SaasErrorCode.PLAN_HAS_TENANTS);

        removeById(id);
        // 级联清理矩阵
        planModuleService.assignModules(id, List.of());
    }

    @Override
    public PlanVO getPlanDetail(Long id) {
        Plan plan = getById(id);
        BizAssert.notNull(plan, SaasErrorCode.PLAN_NOT_FOUND);
        PlanVO vo = PlanConverter.INSTANCE.toVO(plan);
        vo.setModules(planModuleService.listByPlan(id));
        return vo;
    }

    @Override
    public PageResult<PlanVO> listPlans(PlanCriteria criteria, int pageNum, int pageSize) {
        QueryWrapper<Plan> wrapper = QueryBuilder.build(criteria);
        IPage<Plan> page = new Page<>(pageNum, pageSize);
        IPage<Plan> result = page(page, wrapper);
        List<PlanVO> voList = PlanConverter.INSTANCE.toVO(result.getRecords());
        return PageResult.of(voList, result.getTotal(), pageNum, pageSize);
    }

    @Override
    public void assignModules(Long planId, List<PlanModuleDTO> modules) {
        // 委托 PlanModuleService（全量替换矩阵，其内部已 @Transactional）
        planModuleService.assignModules(planId, modules);
    }
}
