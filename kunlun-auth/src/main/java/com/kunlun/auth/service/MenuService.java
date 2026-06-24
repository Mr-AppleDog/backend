package com.kunlun.auth.service;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 菜单/权限服务接口 — extends BaseService<Menu> 自动拥有 CRUD
 * 业务方法：创建菜单 / 菜单树 / 按角色查菜单
 */
public interface MenuService extends BaseService<Menu> {

    /** 创建菜单/权限 */
    Long createMenu(MenuCreateDTO dto);

    /** 更新菜单/权限 — 非空字段覆盖（规则7） */
    void updateMenu(Long id, MenuCreateDTO dto);

    /** 按租户查菜单树 — 返回当前租户的完整菜单树 */
    List<MenuTreeVO> getMenuTree();

    /** 按角色查菜单权限标识列表 — AuthFilter 权限检查用 */
    List<String> getPermissionCodesByRoleIds(List<Long> roleIds);
}
