package com.kunlun.auth.service;

import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 角色服务接口 — extends BaseService<Role> 自动拥有 CRUD
 * 业务方法：创建角色 / 分配菜单给角色 / 分配角色给用户
 */
public interface RoleService extends BaseService<Role> {

    /** 创建角色 */
    Long createRole(RoleCreateDTO dto);

    /** 更新角色 */
    void updateRole(Long id, RoleCreateDTO dto);

    /** 分配菜单给角色 — 角色获得对应的菜单/权限（roleId 路径传 /v1/roles/{id}/assign-menus） */
    void assignMenus(Long roleId, AssignMenuDTO dto);

    /** 分配角色给用户 — 用户获得对应的角色 */
    void assignRoleToUser(Long userId, Long roleId);

    /** 获取用户的所有角色 */
    List<Role> getUserRoles(Long userId);
}
