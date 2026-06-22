package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.RoleMapper;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.UserRoleService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 角色服务实现
 *
 * ⚠️ @Transactional — 分配菜单/分配角色涉及多表操作 → 需要事务保证一致性
 */
@Service
@RequiredArgsConstructor
public class RoleServiceImpl extends BaseServiceImpl<RoleMapper, Role> implements RoleService {

    private final UserRoleService userRoleService;
    private final RoleMenuService roleMenuService;

    @Override
    public Long createRole(RoleCreateDTO dto) {
        long count = lambdaQuery()
                .eq(Role::getRoleCode, dto.getRoleCode())
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.ROLE_CODE_EXISTS);

        Role role = new Role();
        role.setRoleName(dto.getRoleName());
        role.setRoleCode(dto.getRoleCode());
        role.setRemark(dto.getRemark());
        role.setStatus(0);

        save(role);
        return role.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(AssignMenuDTO dto) {
        Role role = getById(dto.getRoleId());
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        roleMenuService.lambdaUpdate()
                .eq(RoleMenu::getRoleId, dto.getRoleId())
                .remove();

        if (CollUtil.isNotEmpty(dto.getMenuIds())) {
            List<RoleMenu> roleMenus = dto.getMenuIds().stream()
                    .map(menuId -> {
                        RoleMenu rm = new RoleMenu();
                        rm.setRoleId(dto.getRoleId());
                        rm.setMenuId(menuId);
                        return rm;
                    })
                    .toList();
            roleMenuService.saveBatch(roleMenus);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoleToUser(Long userId, Long roleId) {
        Role role = getById(roleId);
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        long count = userRoleService.lambdaQuery()
                .eq(UserRole::getUserId, userId)
                .eq(UserRole::getRoleId, roleId)
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.USER_ROLE_EXISTS);

        UserRole ur = new UserRole();
        ur.setUserId(userId);
        ur.setRoleId(roleId);
        userRoleService.save(ur);
    }

    @Override
    public List<Role> getUserRoles(Long userId) {
        List<Long> roleIds = userRoleService.lambdaQuery()
                .eq(UserRole::getUserId, userId)
                .select(UserRole::getRoleId)
                .list()
                .stream()
                .map(UserRole::getRoleId)
                .toList();

        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        return listByIds(roleIds);
    }
}
