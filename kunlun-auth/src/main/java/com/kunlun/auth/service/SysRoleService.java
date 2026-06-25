package com.kunlun.auth.service;

import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.SysRoleCreateDTO;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 平台角色服务 — 操作 sys_role/sys_user_role/sys_role_menu 平台表
 * 接口与 TenantRoleService 同构（设计文档 §2.4 简化路径：先复制两套，跑通后抽 AbstractRbacService）
 */
public interface SysRoleService extends BaseService<SysRole> {

    /** 创建平台角色 */
    Long createRole(SysRoleCreateDTO dto);

    /** 更新平台角色 */
    void updateRole(Long id, SysRoleCreateDTO dto);

    /** 分配菜单给平台角色（操作 sys_role_menu） */
    void assignMenus(Long roleId, AssignMenuDTO dto);

    /** 获取平台用户的所有平台角色（查 sys_user_role + sys_role） */
    List<SysRole> getUserRoles(Long userId);

    /** 获取平台角色的权限码列表（查 sys_role_menu + sys_menu，菜单暂不拆） */
    List<String> getPermissionCodesByRoleIds(List<Long> roleIds);
}
