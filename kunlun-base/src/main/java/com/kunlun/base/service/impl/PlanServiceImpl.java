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
import com.kunlun.base.enums.TenantStatus;
import com.kunlun.base.mapper.PlanMapper;
import com.kunlun.base.model.criteria.PlanCriteria;
import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.PlanCreateDTO;
import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.dto.PlanSubscribeDTO;
import com.kunlun.base.model.dto.PlanUpdateDTO;
import com.kunlun.base.model.entity.Plan;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.PlanVO;
import com.kunlun.base.service.PlanModuleService;
import com.kunlun.base.service.PlanService;
import com.kunlun.base.service.TenantService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.ResultCode;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.context.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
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
    public BaseConverter<?, Plan> getConverter() {
        return PlanConverter.INSTANCE;
    }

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
        // 基类 updateById：查 existing → partialUpdate 非空覆盖 → 持久化
        // planCode 不在 PlanUpdateDTO → 不会被覆盖（保留原值）
        updateById(dto.getId(), PlanConverter.INSTANCE.toEntity(dto));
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

    @Override
    public void subscribePlan(PlanSubscribeDTO dto) {
        // 当前租户从上下文取（base SecurityConfig 已认证 + JwtFilter 设了上下文）
        Long tenantId = SecurityUtils.getTenantId();
        BizAssert.notNull(tenantId, ResultCode.UNAUTHORIZED);

        Tenant tenant = tenantService.getById(tenantId);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        Plan plan = getById(dto.getPlanId());
        applyPlan(tenant, plan);
    }

    @Override
    public void changePlan(PlanSubscribeDTO dto) {
        // 本步与 subscribe 功能等价（都是绑+继承），拆开是为 change 将来单独加降级校验
        // 降级保护预告：应用维度→步骤23（依赖 sys_tenant_module）、配额维度→步骤24 QuotaCheck
        Long tenantId = SecurityUtils.getTenantId();
        BizAssert.notNull(tenantId, ResultCode.UNAUTHORIZED);

        Tenant tenant = tenantService.getById(tenantId);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        Plan plan = getById(dto.getPlanId());
        applyPlan(tenant, plan);
    }

    /**
     * 绑定套餐 + 从套餐继承配额 → updateById
     * licenseType = plan.planType（许可证类型快照）
     * maxUsers    = plan.maxUsers（用户配额）
     * expireTime  = now + plan.durationDays（0 或 null = 永久，不设）
     */
    private void applyPlan(Tenant tenant, Plan plan) {
        BizAssert.notNull(plan, SaasErrorCode.PLAN_NOT_FOUND);
        BizAssert.isTrue(ObjectUtil.equal(plan.getStatus(), PlanStatus.ENABLED.getValue()),
                SaasErrorCode.PLAN_STATUS_INVALID);

        tenant.setPlanId(plan.getId());
        tenant.setLicenseType(plan.getPlanType());
        if (ObjectUtil.isNotNull(plan.getMaxUsers())) {
            tenant.setMaxUsers(plan.getMaxUsers());
        }
        if (ObjectUtil.isNotNull(plan.getDurationDays()) && plan.getDurationDays() > 0) {
            tenant.setExpireTime(LocalDateTime.now().plusDays(plan.getDurationDays()));
        }
        // 套餐可能让已过期租户复活 → 绑定后状态置正常
        tenant.setStatus(TenantStatus.NORMAL.getValue());

        tenantService.updateById(tenant);
    }
}
