package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.criteria.RoleMenuCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.auth.service.RoleService;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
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
 * 角色管理接口 — CRUD + 分配菜单 + 分配用户
 *
 * ⚠️ API 规范：资源复数 roles；写入统一 POST；更新 /update、删除 /delete 结尾；
 *   动作接口用 {id}（assign-menus）；分配角色给用户走 /v1/users/{userId}/roles/{roleId}
 * ⚠️ 三 realm 地基：接口级 @PreAuthorize("@perm.has('tenant:role:...')")，租户域权限码
 */
@Tag(name = "角色管理", description = "角色 CRUD / 分配菜单 / 分配用户")
@RestController
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;
    private final RoleMenuService roleMenuService;

    @Operation(summary = "创建角色")
    @PreAuthorize("@perm.has('tenant:role:add')")
    @AuditLog(module = "角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping("/v1/roles")
    public Result<Long> createRole(@Valid @RequestBody RoleCreateDTO dto) {
        return Result.success(roleService.createRole(dto));
    }

    @Operation(summary = "更新角色")
    @PreAuthorize("@perm.has('tenant:role:edit')")
    @AuditLog(module = "角色", value = "更新角色", type = OperationType.UPDATE)
    @PostMapping("/v1/roles/{id}/update")
    public Result<Void> updateRole(@PathVariable Long id, @Valid @RequestBody RoleCreateDTO dto) {
        roleService.updateRole(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除角色")
    @PreAuthorize("@perm.has('tenant:role:del')")
    @AuditLog(module = "角色", value = "删除角色", type = OperationType.DELETE)
    @PostMapping("/v1/roles/{id}/delete")
    public Result<Void> deleteRole(@PathVariable Long id) {
        roleService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询角色详情")
    @PreAuthorize("@perm.has('tenant:role:read')")
    @GetMapping("/v1/roles/{id}")
    public Result<Role> getRole(@PathVariable Long id) {
        return Result.success(roleService.getById(id));
    }

    @Operation(summary = "查询角色列表")
    @PreAuthorize("@perm.has('tenant:role:list')")
    @GetMapping("/v1/roles/list")
    public Result<List<Role>> listRoles() {
        return Result.success(roleService.list());
    }

    @Operation(summary = "获取角色已分配的菜单ID列表")
    @PreAuthorize("@perm.has('tenant:role:read')")
    @GetMapping("/v1/roles/{id}/menus")
    public Result<List<Long>> getRoleMenuIds(@PathVariable Long id) {
        // 查角色已分配的菜单ID → QueryBuilder
        RoleMenuCriteria criteria = new RoleMenuCriteria();
        criteria.setRoleId(id);
        List<RoleMenu> roleMenus = roleMenuService.list(QueryBuilder.build(criteria));
        List<Long> menuIds = roleMenus.stream()
                .map(RoleMenu::getMenuId)
                .toList();
        return Result.success(menuIds);
    }

    @Operation(summary = "分配菜单给角色")
    @PreAuthorize("@perm.has('tenant:role:perm')")
    @AuditLog(module = "角色", value = "分配菜单给角色", type = OperationType.UPDATE)
    @PostMapping("/v1/roles/{id}/assign-menus")
    public Result<Void> assignMenus(@PathVariable Long id, @Valid @RequestBody AssignMenuDTO dto) {
        roleService.assignMenus(id, dto);
        return Result.success();
    }

    @Operation(summary = "分配角色给用户")
    @PreAuthorize("@perm.has('tenant:role:perm')")
    @AuditLog(module = "角色", value = "分配角色给用户", type = OperationType.UPDATE)
    @PostMapping("/v1/users/{userId}/roles/{roleId}")
    public Result<Void> assignRoleToUser(@PathVariable Long userId, @PathVariable Long roleId) {
        roleService.assignRoleToUser(userId, roleId);
        return Result.success();
    }
}
