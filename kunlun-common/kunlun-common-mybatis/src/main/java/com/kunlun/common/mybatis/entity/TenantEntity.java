package com.kunlun.common.mybatis.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户域实体基类 — 属于某个租户的业务实体继承此类
 *
 * 继承关系：
 *   BaseEntity（无 tenantId）              ← 平台级实体基类
 *   └── TenantEntity extends BaseEntity（+tenantId）  ← 本类，租户域实体基类
 *       └── TreeEntity extends TenantEntity（+parentId/ancestors/sort）  ← 租户域树基类
 *
 * ⚠️ 哪些 Entity extends TenantEntity（表有 tenant_id 列）：
 *    auth：User / Role / UserRole / RoleMenu（sys_user/sys_role/sys_user_role/sys_role_menu）
 *    auth：Menu（经 TreeEntity 间接 extends TenantEntity，sys_menu 有 tenant_id）
 *    base：未来 tenant_user 等租户域表（A-2 拆表后）
 *
 * ⚠️ 哪些 Entity extends BaseEntity（表无 tenant_id 列，平台级）：
 *    base：Tenant / Plan / PlanModule（sys_tenant/sys_plan/sys_plan_module）
 *    未来：SysUser / SysRole（A-2 拆表后的平台域 sys_user/sys_role）
 *
 * 为什么从 BaseEntity 拆出 TenantEntity：
 *    平台域表无 tenant_id 列 → 平台 Entity 不能带 tenantId 字段
 *    （MyBatis-Plus 按字段映射列，表无此列报错）
 *    → BaseEntity 去掉 tenantId（平台域基类），TenantEntity 加回 tenantId（租户域基类）
 *
 * tenantId 填充：
 *    @TableField(fill = FieldFill.INSERT) → AutoFillMetaObjectHandler 在 INSERT 时
 *    从 SecurityUtils.getTenantId() 取值填充（strictInsertFill，不覆盖手动值）
 *    平台级 Entity（extends BaseEntity）无此字段 → strictInsertFill 自动跳过，不填不报错
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TenantEntity extends BaseEntity {

    /**
     * 租户ID — SaaS 数据隔离的核心字段
     *
     * 插入时由 AutoFillMetaObjectHandler 从 SecurityUtils.getTenantId() 自动填充
     * （strictInsertFill 策略：字段为 null 才填，不覆盖手动 set 的值）
     *
     * 平台用户登录后 tenantId 为 null（A-2 拆表后平台域 sys_user 无此列）；
     * 地基阶段现状 Admin 仍为 0（sys_user.tenant_id=0），A-2 拆表后改 null。
     */
    @TableField(fill = FieldFill.INSERT)
    private Long tenantId;
}
