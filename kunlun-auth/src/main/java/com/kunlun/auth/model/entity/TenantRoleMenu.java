package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.TenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户角色-菜单关联实体 — extends TenantEntity
 *
 * 多对多中间表 → 一个角色可以拥有多个菜单/权限 → 一个菜单可以分配给多个角色
 *
 * ⚠️ 关联表也继承 BaseEntity → 审计字段记录"谁分配了这个关联"
 *   → 知道"管理员角色的菜单权限是在什么时候由谁分配的" → 审计合规
 *
 * @TableName("tenant_role_menu") → B SQL 分池改名后
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tenant_role_menu")
public class TenantRoleMenu extends TenantEntity {

    /** 角色ID */
    private Long roleId;

    /** 菜单/权限ID */
    private Long menuId;
}
