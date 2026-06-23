package com.kunlun.base.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.base.constant.BaseConstant;
import com.kunlun.base.converter.TenantConverter;
import com.kunlun.base.enums.LicenseType;
import com.kunlun.base.enums.SaasErrorCode;
import com.kunlun.base.enums.TenantStatus;
import com.kunlun.base.mapper.TenantMapper;
import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Plan;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.base.service.PlanService;
import com.kunlun.base.service.TenantService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 租户服务实现
 *
 * ⚠️ sys_tenant 是 IGNORE_TENANT_TABLE → 所有查询不受租户隔离 → 平台管理员看全部
 * ⚠️ Tenant 实体的 tenantId 字段用 @TableField(exist=false) → 不映射到数据库
 */
@Service
@RequiredArgsConstructor
public class TenantServiceImpl extends BaseServiceImpl<TenantMapper, Tenant> implements TenantService {

    private final PlanService planService;

    @Override
    public Long createTenant(TenantCreateDTO dto) {
        // 检查租户编码唯一性（全局唯一，不受租户隔离）
        // ⚠️ 用 getOne() + BizAssert.isNull() → 语义清晰："这个编码有没有已被占用"
        // ⚠️ 查询经 QueryBuilder.build(criteria)（规则6）— 不裸构造 QueryWrapper
        TenantCriteria criteria = new TenantCriteria();
        criteria.setTenantCode(dto.getTenantCode());
        Tenant existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, SaasErrorCode.TENANT_CODE_EXISTS);

        // 改成：Converter 同名字段拷贝，业务默认值仍由 Service 补（规则7：业务逻辑留 Service）
        Tenant tenant = TenantConverter.INSTANCE.toEntity(dto);
        tenant.setLicenseType(ObjectUtil.isNull(dto.getLicenseType()) ? LicenseType.TRIAL.getValue() : dto.getLicenseType());
        tenant.setStatus(TenantStatus.NORMAL.getValue());
        tenant.setMaxUsers(ObjectUtil.isNull(dto.getMaxUsers()) ? BaseConstant.DEFAULT_MAX_USERS : dto.getMaxUsers());
        tenant.setMaxOrgDepth(ObjectUtil.isNull(dto.getMaxOrgDepth()) ? BaseConstant.DEFAULT_MAX_ORG_DEPTH : dto.getMaxOrgDepth());
        // 试用版过期时间计算
        if (ObjectUtil.equal(tenant.getLicenseType(), LicenseType.TRIAL.getValue())) {
            tenant.setExpireTime(LocalDateTime.now().plusDays(BaseConstant.TRIAL_DAYS));
        }

        // 若指定套餐 → 从套餐继承 licenseType/maxUsers/时长，覆盖默认（步骤21）
        // ⚠️ 步骤22「开通流程」会做完整开通（建租户+初始化管理员/菜单+继承套餐），本步只支持关联
        if (ObjectUtil.isNotNull(dto.getPlanId())) {
            Plan plan = planService.getById(dto.getPlanId());
            BizAssert.notNull(plan, SaasErrorCode.PLAN_NOT_FOUND);
            tenant.setPlanId(dto.getPlanId());
            tenant.setLicenseType(plan.getPlanType());
            tenant.setMaxUsers(plan.getMaxUsers());
            // 套餐时长 → 过期时间（0=永久，不设 expireTime）
            if (ObjectUtil.isNotNull(plan.getDurationDays()) && plan.getDurationDays() > 0) {
                tenant.setExpireTime(LocalDateTime.now().plusDays(plan.getDurationDays()));
            }
        }

        save(tenant);
        return tenant.getId();
    }

    @Override
    public void updateTenant(TenantUpdateDTO dto) {
        Tenant tenant = getById(dto.getId());
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        // ⚠️ tenantCode 不可改 → 更新时不接收 tenantCode → 不会覆盖
        // 非空字段覆盖由 toUpdateEntity 一次完成（@BeanMapping IGNORE → null 跳过，保留原值）
        // 行为差异：空串("")仍会覆盖（原 isNotEmpty 跳过空串，当前业务接受）
        TenantConverter.INSTANCE.toUpdateEntity(dto, tenant);

        updateById(tenant);
    }

    @Override
    public void suspendTenant(Long tenantId) {
        Tenant tenant = getById(tenantId);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        Integer status = tenant.getStatus();
        // 已暂停 → 不重复操作（这里抛 TENANT_SUSPENDED 语义才准确：它确实已暂停）
        BizAssert.isFalse(ObjectUtil.equal(status, TenantStatus.SUSPENDED.getValue()),
                SaasErrorCode.TENANT_SUSPENDED);
        // 仅 NORMAL 可暂停；已过期等非正常态 → 状态异常（引导先续费）
        BizAssert.isTrue(ObjectUtil.equal(status, TenantStatus.NORMAL.getValue()),
                SaasErrorCode.TENANT_STATUS_INVALID);

        tenant.setStatus(TenantStatus.SUSPENDED.getValue());
        updateById(tenant);
    }

    @Override
    public void resumeTenant(Long tenantId) {
        Tenant tenant = getById(tenantId);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        // 恢复前校验"未过期"：
        //   expireTime 为 null（永久有效）或 >= now → 可恢复
        //   expireTime < now → 已过期，需先续期（更新 expireTime）才能恢复
        // ⚠️ 把"可恢复"直接写成断言条件，不用 BizAssert.isTrue(false, ...) 那种"断言永假"的反模式
        BizAssert.isTrue(ObjectUtil.isNull(tenant.getExpireTime())
                        || !tenant.getExpireTime().isBefore(LocalDateTime.now()),
                SaasErrorCode.TENANT_EXPIRED);

        tenant.setStatus(TenantStatus.NORMAL.getValue());
        updateById(tenant);
    }

    @Override
    public PageResult<TenantVO> listTenants(TenantCriteria criteria, int pageNum, int pageSize) {
        // 排序由 TenantCriteria 的 @QueryOrder(column="create_time", desc=true) 声明 → QueryBuilder 自动拼
        QueryWrapper<Tenant> wrapper = QueryBuilder.build(criteria);

        IPage<Tenant> page = new Page<>(pageNum, pageSize);
        IPage<Tenant> result = page(page, wrapper);

        // Tenant → TenantVO（用 Converter 集合版，省 stream）
        List<TenantVO> voList = TenantConverter.INSTANCE.toVO(result.getRecords());

        return PageResult.of(voList, result.getTotal(), pageNum, pageSize);
    }

    @Override
    public TenantVO getTenantDetail(Long id) {
        Tenant tenant = getById(id);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);
        return TenantConverter.INSTANCE.toVO(tenant);
    }
}
