package com.kunlun.base.model.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 套餐实体 — 平台级表（所有租户共享同一套套餐定义）
 *
 * ⚠️ sys_plan 是 IGNORE_TENANT_TABLES 之一 → 不受租户隔离 → 平台管理员管理所有套餐
 * ⚠️ 和 Tenant 同理：tenantId 用 @TableField(exist=false) 排除（平台级表无 tenant_id 列）
 *
 * 字段设计：
 *   - planCode 全局唯一（套餐编码，如 TRIAL/STANDARD/PREMIUM）
 *   - planType 许可证类型（复用 LicenseType 枚举：0试用1标准2高级）→ licenseType 快照的来源
 *   - price 套餐价格（元，BigDecimal；计费逻辑在 Phase 8+，本步只存）
 *   - durationDays 套餐时长（0=永久；开通时算 expireTime = now + durationDays）
 *   - maxUsers/maxStorageMb 配额上限 → 租户开通时继承到 sys_tenant
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_plan")
public class Plan extends BaseEntity {

    /** 套餐名称 — "试用版"、"标准版"、"高级版" */
    private String planName;

    /** 套餐编码 — "TRIAL"、"STANDARD"、"PREMIUM"，全局唯一 */
    private String planCode;

    /** 许可证类型 — 0=试用 1=标准 2=高级（对应 LicenseType 枚举）→ 租户 licenseType 快照的来源 */
    private Integer planType;

    /** 套餐状态 — 0=启用 1=停用（对应 PlanStatus 枚举）→ 停用的套餐不可被新租户选择 */
    private Integer status;

    /** 套餐价格（元）— 计费在 Phase 8+，本步只存值 */
    private BigDecimal price;

    /** 套餐时长（天）— 0=永久；开通租户时 expireTime = now + durationDays */
    private Integer durationDays;

    /** 用户配额上限 — 租户开通时继承到 sys_tenant.max_users */
    private Integer maxUsers;

    /** 存储配额上限（MB）— 租户开通时继承（步骤23 QuotaCheck 用） */
    private Integer maxStorageMb;

    /** 排序 — 数字小的排前 */
    private Integer sort;

    /** 套餐描述 */
    private String description;

    /** 平台级表无 tenant_id 列 → 排除继承来的字段 */
    @TableField(exist = false)
    private Long tenantId;
}
