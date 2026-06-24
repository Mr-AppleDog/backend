package com.kunlun.auth.controller.v1;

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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 菜单/权限管理接口 — CRUD + 菜单树
 *
 * ⚠️ API 规范：资源复数 menus；写入统一 POST；更新 /update、删除 /delete 结尾
 * ⚠️ 三 realm 地基：接口级 @PreAuthorize("@perm.has('tenant:menu:...')")，租户域权限码
 */
@Tag(name = "菜单管理", description = "菜单/权限 CRUD / 菜单树")
@RestController
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;

    @Operation(summary = "创建菜单/权限")
    @PreAuthorize("@perm.has('tenant:menu:add')")
    @AuditLog(module = "菜单", value = "创建菜单", type = OperationType.INSERT)
    @PostMapping("/v1/menus")
    public Result<Long> createMenu(@Valid @RequestBody MenuCreateDTO dto) {
        return Result.success(menuService.createMenu(dto));
    }

    @Operation(summary = "更新菜单/权限")
    @PreAuthorize("@perm.has('tenant:menu:edit')")
    @AuditLog(module = "菜单", value = "更新菜单", type = OperationType.UPDATE)
    @PostMapping("/v1/menus/{id}/update")
    public Result<Void> updateMenu(@PathVariable Long id, @Valid @RequestBody MenuCreateDTO dto) {
        menuService.updateMenu(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除菜单/权限")
    @PreAuthorize("@perm.has('tenant:menu:delete')")
    @AuditLog(module = "菜单", value = "删除菜单", type = OperationType.DELETE)
    @PostMapping("/v1/menus/{id}/delete")
    public Result<Void> deleteMenu(@PathVariable Long id) {
        menuService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询菜单详情")
    @PreAuthorize("@perm.has('tenant:menu:read')")
    @GetMapping("/v1/menus/{id}")
    public Result<Menu> getMenu(@PathVariable Long id) {
        return Result.success(menuService.getById(id));
    }

    @Operation(summary = "查询菜单列表")
    @PreAuthorize("@perm.has('tenant:menu:list')")
    @GetMapping("/v1/menus/list")
    public Result<List<Menu>> listMenus() {
        return Result.success(menuService.list());
    }

    @Operation(summary = "获取菜单树 — 前端渲染菜单用")
    @PreAuthorize("@perm.has('tenant:menu:list')")
    @GetMapping("/v1/menus/tree")
    public Result<List<MenuTreeVO>> getMenuTree() {
        return Result.success(menuService.getMenuTree());
    }
}
