package com.kunlun.base.model.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 套餐-模块矩阵实体 — 哪个套餐包含哪些模块（应用）
 *
 * ⚠️ sys_plan_module 是 IGNORE_TENANT_TABLES 之一 → 平台级，不受租户隔离
 * ⚠️ module_code 是字符串标识（如 "mall"/"blog"），暂不外键关联
 *   → 未来应用市场建 sys_module（应用注册表）时会约束这些 code
 *   → 本步用字符串解耦，不依赖未建的 Phase 7 应用服务
 *
 * 唯一键：(plan_id, module_code) → 一个套餐下同一模块只能有一条
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_plan_module")
public class PlanModule extends BaseEntity {

    /** 套餐ID — 关联 sys_plan.id */
    private Long planId;

    /** 模块编码 — "mall"/"blog"/"delivery"，未来对应 sys_module.module_code */
    private String moduleCode;

    /** 模块名称快照 — "商城"/"博客"（展示用，避免每次 JOIN） */
    private String moduleName;

    /** 是否包含 — 1=套餐包含此模块 0=不包含 */
    private Integer enabled;

    /** 平台级表无 tenant_id 列 → 排除 */
    @TableField(exist = false)
    private Long tenantId;
}
