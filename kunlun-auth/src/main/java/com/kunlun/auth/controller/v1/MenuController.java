package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.converter.MenuConverter;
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
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;

    @Operation(summary = "创建菜单/权限")
    @AuditLog(module = "菜单", value = "创建菜单", type = OperationType.INSERT)
    @PostMapping("/v1/menu")
    public Result<Long> createMenu(@Valid @RequestBody MenuCreateDTO dto) {
        return Result.success(menuService.createMenu(dto));
    }

    @Operation(summary = "更新菜单/权限")
    @AuditLog(module = "菜单", value = "更新菜单", type = OperationType.UPDATE)
    @PutMapping("/v1/menu/{id}")
    public Result<Void> updateMenu(@PathVariable Long id, @Valid @RequestBody MenuCreateDTO dto) {
        // Converter 同名字段拷贝，路径参数 id 由 Controller 补（规则7：业务逻辑留调用处）
        Menu menu = MenuConverter.INSTANCE.toEntity(dto);
        menu.setId(id);
        menuService.updateById(menu);
        return Result.success();
    }

    @Operation(summary = "删除菜单/权限")
    @AuditLog(module = "菜单", value = "删除菜单", type = OperationType.DELETE)
    @DeleteMapping("/v1/menu/{id}")
    public Result<Void> deleteMenu(@PathVariable Long id) {
        menuService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询菜单详情")
    @GetMapping("/v1/menu/{id}")
    public Result<Menu> getMenu(@PathVariable Long id) {
        return Result.success(menuService.getById(id));
    }

    @Operation(summary = "查询菜单列表")
    @GetMapping("/v1/menu/list")
    public Result<List<Menu>> listMenus() {
        return Result.success(menuService.list());
    }

    @Operation(summary = "获取菜单树 — 前端渲染菜单用")
    @GetMapping("/v1/menu/tree")
    public Result<List<MenuTreeVO>> getMenuTree() {
        return Result.success(menuService.getMenuTree());
    }
}
