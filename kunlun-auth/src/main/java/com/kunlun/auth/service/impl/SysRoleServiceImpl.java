package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.auth.converter.SysRoleConverter;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.SysRoleMapper;
import com.kunlun.auth.mapper.SysRoleMenuMapper;
import com.kunlun.auth.mapper.SysUserRoleMapper;
import com.kunlun.auth.model.criteria.MenuCriteria;
import com.kunlun.auth.model.criteria.SysRoleCriteria;
import com.kunlun.auth.model.criteria.SysRoleMenuCriteria;
import com.kunlun.auth.model.criteria.SysUserRoleCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.SysRoleCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.SysRoleMenu;
import com.kunlun.auth.model.entity.SysUserRole;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 平台角色服务实现 — 操作 sys_role/sys_user_role/sys_role_menu 平台表
 *
 * ⚠️ 同构 TenantRoleServiceImpl（租户域），仅改 Mapper/Entity 指向平台表
 *    设计文档 §2.4：先复制两套，跑通后抽 AbstractRbacService（本版不抽，两段重复有意为之）
 *
 * ⚠️ 菜单不拆（sys_menu 单表）：getPermissionCodesByRoleIds 查 sys_role_menu → sys_menu
 *    复用 MenuService.list 查 sys_menu（平台 admin tenantId=null → 拦截器放行查平台模板菜单）
 *
 * ⚠️ §8.2 注入 SysUserRoleMapper/SysRoleMenuMapper（直连，不建 SysRoleMenuService，B 简化）
 *    assignMenus 批量插关联用循环 insert（关联表数据量小，可接受）
 */
@Service
@RequiredArgsConstructor
public class SysRoleServiceImpl extends BaseServiceImpl<SysRoleMapper, SysRole> implements SysRoleService {

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMenuMapper sysRoleMenuMapper;
    private final MenuService menuService;

    @Override
    public BaseConverter<?, SysRole> getConverter() {
        return SysRoleConverter.INSTANCE;
    }

    @Override
    public Long createRole(SysRoleCreateDTO dto) {
        // 检查角色编码唯一性 → QueryBuilder + BizAssert.isNull
        SysRoleCriteria criteria = new SysRoleCriteria();
        criteria.setRoleCode(dto.getRoleCode());
        SysRole existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.ROLE_CODE_EXISTS);

        // Converter 同名字段拷贝，status 默认值由 Service 补（规则7）
        SysRole role = SysRoleConverter.INSTANCE.toEntity(dto);
        role.setStatus(0);

        save(role);
        return role.getId();
    }

    @Override
    public void updateRole(Long id, SysRoleCreateDTO dto) {
        // 基类 updateById：查 existing → partialUpdate 非空覆盖 → 持久化（统一更新范式）
        updateById(id, SysRoleConverter.INSTANCE.toEntity(dto));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(Long roleId, AssignMenuDTO dto) {
        SysRole role = getById(roleId);
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        // 删除原有角色-菜单关联 → QueryBuilder 构建 delete 条件
        SysRoleMenuCriteria criteria = new SysRoleMenuCriteria();
        criteria.setRoleId(roleId);
        sysRoleMenuMapper.delete(QueryBuilder.build(criteria));

        if (CollUtil.isNotEmpty(dto.getMenuIds())) {
            dto.getMenuIds().forEach(menuId -> {
                SysRoleMenu rm = new SysRoleMenu();
                rm.setRoleId(roleId);
                rm.setMenuId(menuId);
                sysRoleMenuMapper.insert(rm);
            });
        }
    }

    @Override
    public List<SysRole> getUserRoles(Long userId) {
        // 查用户的角色ID列表 → sys_user_role（user_id=userId）
        SysUserRoleCriteria criteria = new SysUserRoleCriteria();
        criteria.setUserId(userId);
        List<SysUserRole> userRoles = sysUserRoleMapper.selectList(QueryBuilder.build(criteria));

        List<Long> roleIds = userRoles.stream()
                .map(SysUserRole::getRoleId)
                .toList();

        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        // 按 role_ids 批量查 sys_role（listByIds → baseMapper.selectBatchIds）
        return listByIds(roleIds);
    }

    @Override
    public List<String> getPermissionCodesByRoleIds(List<Long> roleIds) {
        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        // 查平台角色关联的菜单ID → sys_role_menu（IN roleIds 下推 SQL）
        SysRoleMenuCriteria rmCriteria = new SysRoleMenuCriteria();
        rmCriteria.setRoleIds(roleIds);
        List<Long> menuIds = sysRoleMenuMapper.selectList(QueryBuilder.build(rmCriteria))
                .stream()
                .map(SysRoleMenu::getMenuId)
                .toList();

        if (CollUtil.isEmpty(menuIds)) {
            return List.of();
        }

        // 查菜单权限标识 → sys_menu（菜单不拆；平台 admin tenantId=null → 拦截器放行）
        // ⚠️ 规则6：查询返回完整 Entity，不 .select() 投影 → 取 permission 字段在内存完成
        MenuCriteria menuCriteria = new MenuCriteria();
        menuCriteria.setStatus(0);
        menuCriteria.setIds(menuIds);
        menuCriteria.setHasPermission(true);

        return menuService.list(QueryBuilder.build(menuCriteria)).stream()
                .map(Menu::getPermission)
                .filter(StrUtil::isNotBlank)   // 过滤空 permission（防 SimpleGrantedAuthority 空白异常）
                .toList();
    }
}
