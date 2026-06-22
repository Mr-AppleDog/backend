package com.kunlun.auth.controller;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.auth.service.MenuService;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 菜单/权限管理接口 — CRUD + 菜单树
 */
@Tag(name = "菜单管理", description = "菜单/权限 CRUD / 菜单树")
@RestController
@RequestMapping("/menu")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;

    @Operation(summary = "创建菜单/权限")
    @AuditLog(module = "菜单", value = "创建菜单", type = OperationType.INSERT)
    @PostMapping
    public Result<Long> createMenu(@Valid @RequestBody MenuCreateDTO dto) {
        return Result.success(menuService.createMenu(dto));
    }

    @Operation(summary = "更新菜单/权限")
    @AuditLog(module = "菜单", value = "更新菜单", type = OperationType.UPDATE)
    @PutMapping("/{id}")
    public Result<Void> updateMenu(@PathVariable Long id, @Valid @RequestBody MenuCreateDTO dto) {
        Menu menu = new Menu();
        menu.setId(id);
        menu.setParentId(dto.getParentId());
        menu.setMenuName(dto.getMenuName());
        menu.setMenuCode(dto.getMenuCode());
        menu.setMenuType(dto.getMenuType());
        menu.setPath(dto.getPath());
        menu.setComponent(dto.getComponent());
        menu.setIcon(dto.getIcon());
        menu.setVisible(dto.getVisible());
        menu.setPermission(dto.getPermission());
        menuService.updateById(menu);
        return Result.success();
    }

    @Operation(summary = "删除菜单/权限")
    @AuditLog(module = "菜单", value = "删除菜单", type = OperationType.DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> deleteMenu(@PathVariable Long id) {
        menuService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询菜单详情")
    @GetMapping("/{id}")
    public Result<Menu> getMenu(@PathVariable Long id) {
        return Result.success(menuService.getById(id));
    }

    @Operation(summary = "查询菜单列表")
    @GetMapping("/list")
    public Result<List<Menu>> listMenus() {
        return Result.success(menuService.list());
    }

    @Operation(summary = "获取菜单树 — 前端渲染菜单用")
    @GetMapping("/tree")
    public Result<List<MenuTreeVO>> getMenuTree() {
        return Result.success(menuService.getMenuTree());
    }
}
