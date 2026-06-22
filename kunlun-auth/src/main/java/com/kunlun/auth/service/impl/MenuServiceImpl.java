package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.kunlun.auth.model.criteria.MenuCriteria;
import com.kunlun.auth.model.criteria.RoleMenuCriteria;
import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.MenuMapper;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 菜单/权限服务实现 — 所有查询通过 QueryBuilder 构建
 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl extends BaseServiceImpl<MenuMapper, Menu> implements MenuService {

    private final RoleMenuService roleMenuService;

    @Override
    public Long createMenu(MenuCreateDTO dto) {
        // 检查菜单编码唯一性 → QueryBuilder + BizAssert.isNull
        MenuCriteria criteria = new MenuCriteria();
        criteria.setMenuCode(dto.getMenuCode());
        Menu existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.MENU_CODE_EXISTS);

        String ancestors;
        if (ObjectUtil.equal(dto.getParentId(), MybatisConstant.ROOT_PARENT_ID)) {
            ancestors = MybatisConstant.ROOT_ANCESTORS;
        } else {
            Menu parentMenu = getById(dto.getParentId());
            BizAssert.notNull(parentMenu, AuthErrorCode.MENU_PARENT_NOT_FOUND);
            ancestors = parentMenu.getAncestors() + "," + parentMenu.getId();
        }

        Menu menu = new Menu();
        menu.setParentId(dto.getParentId());
        menu.setAncestors(ancestors);
        menu.setMenuName(dto.getMenuName());
        menu.setMenuCode(dto.getMenuCode());
        menu.setMenuType(dto.getMenuType());
        menu.setPath(dto.getPath());
        menu.setComponent(dto.getComponent());
        menu.setIcon(dto.getIcon());
        menu.setVisible(dto.getVisible());
        menu.setStatus(0);
        menu.setPermission(dto.getPermission());

        save(menu);
        return menu.getId();
    }

    @Override
    public List<MenuTreeVO> getMenuTree() {
        // 查所有启用菜单 → QueryBuilder（@QueryOrder 自动排序）
        MenuCriteria criteria = new MenuCriteria();
        criteria.setStatus(0);
        List<Menu> allMenus = list(QueryBuilder.build(criteria));

        if (CollUtil.isEmpty(allMenus)) {
            return List.of();
        }

        List<MenuTreeVO> voList = allMenus.stream()
                .map(this::toMenuTreeVO)
                .toList();

        Map<Long, List<MenuTreeVO>> parentMap = voList.stream()
                .collect(Collectors.groupingBy(MenuTreeVO::getParentId));

        return buildTree(parentMap, MybatisConstant.ROOT_PARENT_ID);
    }

    @Override
    public List<String> getPermissionCodesByRoleIds(List<Long> roleIds) {
        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        // 查角色关联的菜单ID → QueryBuilder
        RoleMenuCriteria rmCriteria = new RoleMenuCriteria();
        // ⚠️ IN 查询需要手动加 → QueryBuilder 目前不支持 @Query(type=IN)
        // → 先用 QueryBuilder 构建基础条件 + 手动加 .in()
        List<Long> menuIds = roleMenuService.list(QueryBuilder.build(rmCriteria))
                .stream()
                .filter(rm -> roleIds.contains(rm.getRoleId()))
                .map(RoleMenu::getMenuId)
                .toList();

        if (CollUtil.isEmpty(menuIds)) {
            return List.of();
        }

        // 查菜单权限标识 → QueryBuilder
        MenuCriteria menuCriteria = new MenuCriteria();
        menuCriteria.setMenuType(2);
        menuCriteria.setStatus(0);
        QueryWrapper<Menu> menuWrapper = QueryBuilder.build(menuCriteria);
        menuWrapper.in("id", menuIds)
                .isNotNull("permission")
                .select("permission");

        return list(menuWrapper).stream()
                .map(Menu::getPermission)
                .toList();
    }

    // ===== 辅助方法 =====

    private MenuTreeVO toMenuTreeVO(Menu menu) {
        MenuTreeVO vo = new MenuTreeVO();
        vo.setId(menu.getId());
        vo.setParentId(menu.getParentId());
        vo.setMenuName(menu.getMenuName());
        vo.setMenuCode(menu.getMenuCode());
        vo.setMenuType(menu.getMenuType());
        vo.setPath(menu.getPath());
        vo.setComponent(menu.getComponent());
        vo.setIcon(menu.getIcon());
        vo.setSort(menu.getSort());
        vo.setVisible(menu.getVisible());
        vo.setPermission(menu.getPermission());
        vo.setChildren(new ArrayList<>());
        return vo;
    }

    private List<MenuTreeVO> buildTree(Map<Long, List<MenuTreeVO>> parentMap, Long parentId) {
        List<MenuTreeVO> children = parentMap.get(parentId);
        if (CollUtil.isEmpty(children)) {
            return List.of();
        }
        for (MenuTreeVO child : children) {
            child.setChildren(buildTree(parentMap, child.getId()));
        }
        return children;
    }
}
