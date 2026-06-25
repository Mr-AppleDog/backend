package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 平台 角色-菜单关联（无 tenant_id，role_id→sys_role.id, menu_id→sys_menu.id 菜单暂不拆） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_menu")
public class SysRoleMenu extends BaseEntity {
    private Long roleId;
    private Long menuId;
}
