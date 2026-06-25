package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.auth.converter.MenuConverter;
import com.kunlun.auth.model.criteria.MenuCriteria;
import com.kunlun.auth.model.criteria.TenantRoleMenuCriteria;
import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.entity.TenantRoleMenu;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.MenuMapper;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.TenantRoleMenuService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 菜单/权限服务实现 — 所有查询通过 QueryBuilder 构建
 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl extends BaseServiceImpl<MenuMapper, Menu> implements MenuService {

    private final TenantRoleMenuService tenantRoleMenuService;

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

        // Converter 同名字段拷贝，ancestors/status 等业务字段由 Service 补（规则7）
        Menu menu = MenuConverter.INSTANCE.toEntity(dto);
        menu.setAncestors(ancestors);   // 计算字段 → Service 补
        menu.setStatus(0);               // 默认值 → Service 补

        save(menu);
        return menu.getId();
    }

    @Override
    public BaseConverter<?, Menu> getConverter() {
        return MenuConverter.INSTANCE;
    }

    @Override
    public void updateMenu(Long id, MenuCreateDTO dto) {
        // 基类 updateById：查 existing → partialUpdate 非空覆盖 → 持久化（统一更新范式）
        updateById(id, MenuConverter.INSTANCE.toEntity(dto));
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
                .map(MenuConverter.INSTANCE::toTreeVO)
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

        // 查角色关联的菜单ID → QueryBuilder（roleIds 作为 IN 条件下推到 SQL，不查全表再内存 filter）
        TenantRoleMenuCriteria rmCriteria = new TenantRoleMenuCriteria();
        rmCriteria.setRoleIds(roleIds);
        List<Long> menuIds = tenantRoleMenuService.list(QueryBuilder.build(rmCriteria))
                .stream()
                .map(TenantRoleMenu::getMenuId)
                .toList();

        if (CollUtil.isEmpty(menuIds)) {
            return List.of();
        }

        // 查菜单权限标识 → QueryBuilder（ids 用 IN，hasPermission 用 IS_NOT_NULL）
        // ⚠️ 规则6：查询返回完整 Entity，不 .select() 投影 → 取 permission 字段在内存里完成
        // ⚠️ 三 realm 地基：不限定 menuType=2 → 二级菜单(页面访问权限 tenant:xxx:list)
        //   与按钮(操作权限 tenant:xxx:add/del/...)统一加载进 LoginUser.permissions
        MenuCriteria menuCriteria = new MenuCriteria();
        menuCriteria.setStatus(0);
        menuCriteria.setIds(menuIds);
        menuCriteria.setHasPermission(true);

        return list(QueryBuilder.build(menuCriteria)).stream()
                .map(Menu::getPermission)
                .filter(StrUtil::isNotBlank)   // 过滤空 permission（防 SimpleGrantedAuthority 空白异常 + IS_NOT_NULL 不过滤空串）
                .toList();
    }

    // ===== 辅助方法 =====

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
