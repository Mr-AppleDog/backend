package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.model.criteria.RoleCriteria;
import com.kunlun.auth.model.criteria.RoleMenuCriteria;
import com.kunlun.auth.model.criteria.UserRoleCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.RoleMapper;
import com.kunlun.auth.converter.RoleConverter;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.UserRoleService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 角色服务实现 — 所有查询通过 QueryBuilder 构建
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
        // 检查角色编码唯一性 → QueryBuilder + BizAssert.isNull
        RoleCriteria criteria = new RoleCriteria();
        criteria.setRoleCode(dto.getRoleCode());
        Role existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.ROLE_CODE_EXISTS);

        // Converter 同名字段拷贝，status 默认值由 Service 补（规则7）
        Role role = RoleConverter.INSTANCE.toEntity(dto);
        role.setStatus(0);

        save(role);
        return role.getId();
    }

    @Override
    public BaseConverter<?, Role> getConverter() {
        return RoleConverter.INSTANCE;
    }

    @Override
    public void updateRole(Long id, RoleCreateDTO dto) {
        // 基类 updateById：查 existing → partialUpdate 非空覆盖 → 持久化（统一更新范式）
        updateById(id, RoleConverter.INSTANCE.toEntity(dto));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(Long roleId, AssignMenuDTO dto) {
        Role role = getById(roleId);
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        // 删除原有角色-菜单关联 → QueryBuilder 构建 remove 条件
        RoleMenuCriteria criteria = new RoleMenuCriteria();
        criteria.setRoleId(roleId);
        roleMenuService.remove(QueryBuilder.build(criteria));

        if (CollUtil.isNotEmpty(dto.getMenuIds())) {
            List<RoleMenu> roleMenus = dto.getMenuIds().stream()
                    .map(menuId -> {
                        RoleMenu rm = new RoleMenu();
                        rm.setRoleId(roleId);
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

        // 检查重复分配 → QueryBuilder + BizAssert.isNull
        UserRoleCriteria criteria = new UserRoleCriteria();
        criteria.setUserId(userId);
        criteria.setRoleId(roleId);
        UserRole existing = userRoleService.getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.USER_ROLE_EXISTS);

        UserRole ur = new UserRole();
        ur.setUserId(userId);
        ur.setRoleId(roleId);
        userRoleService.save(ur);
    }

    @Override
    public List<Role> getUserRoles(Long userId) {
        // 查用户的角色ID列表 → QueryBuilder 构建
        UserRoleCriteria criteria = new UserRoleCriteria();
        criteria.setUserId(userId);
        List<UserRole> userRoles = userRoleService.list(QueryBuilder.build(criteria));

        List<Long> roleIds = userRoles.stream()
                .map(UserRole::getRoleId)
                .toList();

        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        return listByIds(roleIds);
    }
}
