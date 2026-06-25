package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.model.criteria.TenantRoleCriteria;
import com.kunlun.auth.model.criteria.TenantRoleMenuCriteria;
import com.kunlun.auth.model.criteria.TenantUserRoleCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.TenantRoleMenu;
import com.kunlun.auth.model.entity.TenantUserRole;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.TenantRoleMapper;
import com.kunlun.auth.converter.TenantRoleConverter;
import com.kunlun.auth.service.TenantRoleMenuService;
import com.kunlun.auth.service.TenantRoleService;
import com.kunlun.auth.service.TenantUserRoleService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 租户角色服务实现 — 所有查询通过 QueryBuilder 构建
 *
 * ⚠️ @Transactional — 分配菜单/分配角色涉及多表操作 → 需要事务保证一致性
 */
@Service
@RequiredArgsConstructor
public class TenantRoleServiceImpl extends BaseServiceImpl<TenantRoleMapper, TenantRole> implements TenantRoleService {

    private final TenantUserRoleService tenantUserRoleService;
    private final TenantRoleMenuService tenantRoleMenuService;

    @Override
    public Long createRole(RoleCreateDTO dto) {
        // 检查角色编码唯一性 → QueryBuilder + BizAssert.isNull
        TenantRoleCriteria criteria = new TenantRoleCriteria();
        criteria.setRoleCode(dto.getRoleCode());
        TenantRole existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.ROLE_CODE_EXISTS);

        // Converter 同名字段拷贝，status 默认值由 Service 补（规则7）
        TenantRole role = TenantRoleConverter.INSTANCE.toEntity(dto);
        role.setStatus(0);

        save(role);
        return role.getId();
    }

    @Override
    public BaseConverter<?, TenantRole> getConverter() {
        return TenantRoleConverter.INSTANCE;
    }

    @Override
    public void updateRole(Long id, RoleCreateDTO dto) {
        // 基类 updateById：查 existing → partialUpdate 非空覆盖 → 持久化（统一更新范式）
        updateById(id, TenantRoleConverter.INSTANCE.toEntity(dto));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(Long roleId, AssignMenuDTO dto) {
        TenantRole role = getById(roleId);
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        // 删除原有角色-菜单关联 → QueryBuilder 构建 remove 条件
        TenantRoleMenuCriteria criteria = new TenantRoleMenuCriteria();
        criteria.setRoleId(roleId);
        tenantRoleMenuService.remove(QueryBuilder.build(criteria));

        if (CollUtil.isNotEmpty(dto.getMenuIds())) {
            List<TenantRoleMenu> roleMenus = dto.getMenuIds().stream()
                    .map(menuId -> {
                        TenantRoleMenu rm = new TenantRoleMenu();
                        rm.setRoleId(roleId);
                        rm.setMenuId(menuId);
                        return rm;
                    })
                    .toList();
            tenantRoleMenuService.saveBatch(roleMenus);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoleToUser(Long userId, Long roleId) {
        TenantRole role = getById(roleId);
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        // 检查重复分配 → QueryBuilder + BizAssert.isNull
        TenantUserRoleCriteria criteria = new TenantUserRoleCriteria();
        criteria.setUserId(userId);
        criteria.setRoleId(roleId);
        TenantUserRole existing = tenantUserRoleService.getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.USER_ROLE_EXISTS);

        TenantUserRole ur = new TenantUserRole();
        ur.setUserId(userId);
        ur.setRoleId(roleId);
        tenantUserRoleService.save(ur);
    }

    @Override
    public List<TenantRole> getUserRoles(Long userId) {
        // 查用户的角色ID列表 → QueryBuilder 构建
        TenantUserRoleCriteria criteria = new TenantUserRoleCriteria();
        criteria.setUserId(userId);
        List<TenantUserRole> userRoles = tenantUserRoleService.list(QueryBuilder.build(criteria));

        List<Long> roleIds = userRoles.stream()
                .map(TenantUserRole::getRoleId)
                .toList();

        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        return listByIds(roleIds);
    }
}
