package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.criteria.TenantRoleMenuCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.TenantRoleMenu;
import com.kunlun.auth.service.TenantRoleMenuService;
import com.kunlun.auth.service.TenantRoleService;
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

    private final TenantRoleService tenantRoleService;
    private final TenantRoleMenuService tenantRoleMenuService;

    @Operation(summary = "创建角色")
    @PreAuthorize("@perm.has('tenant:role:add')")
    @AuditLog(module = "角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping("/v1/roles")
    public Result<Long> createRole(@Valid @RequestBody RoleCreateDTO dto) {
        return Result.success(tenantRoleService.createRole(dto));
    }

    @Operation(summary = "更新角色")
    @PreAuthorize("@perm.has('tenant:role:edit')")
    @AuditLog(module = "角色", value = "更新角色", type = OperationType.UPDATE)
    @PostMapping("/v1/roles/{id}/update")
    public Result<Void> updateRole(@PathVariable Long id, @Valid @RequestBody RoleCreateDTO dto) {
        tenantRoleService.updateRole(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除角色")
    @PreAuthorize("@perm.has('tenant:role:del')")
    @AuditLog(module = "角色", value = "删除角色", type = OperationType.DELETE)
    @PostMapping("/v1/roles/{id}/delete")
    public Result<Void> deleteRole(@PathVariable Long id) {
        tenantRoleService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询角色详情")
    @PreAuthorize("@perm.has('tenant:role:read')")
    @GetMapping("/v1/roles/{id}")
    public Result<TenantRole> getRole(@PathVariable Long id) {
        return Result.success(tenantRoleService.getById(id));
    }

    @Operation(summary = "查询角色列表")
    @PreAuthorize("@perm.has('tenant:role:list')")
    @GetMapping("/v1/roles/list")
    public Result<List<TenantRole>> listRoles() {
        return Result.success(tenantRoleService.list());
    }

    @Operation(summary = "获取角色已分配的菜单ID列表")
    @PreAuthorize("@perm.has('tenant:role:read')")
    @GetMapping("/v1/roles/{id}/menus")
    public Result<List<Long>> getRoleMenuIds(@PathVariable Long id) {
        // 查角色已分配的菜单ID → QueryBuilder
        TenantRoleMenuCriteria criteria = new TenantRoleMenuCriteria();
        criteria.setRoleId(id);
        List<TenantRoleMenu> roleMenus = tenantRoleMenuService.list(QueryBuilder.build(criteria));
        List<Long> menuIds = roleMenus.stream()
                .map(TenantRoleMenu::getMenuId)
                .toList();
        return Result.success(menuIds);
    }

    @Operation(summary = "分配菜单给角色")
    @PreAuthorize("@perm.has('tenant:role:perm')")
    @AuditLog(module = "角色", value = "分配菜单给角色", type = OperationType.UPDATE)
    @PostMapping("/v1/roles/{id}/assign-menus")
    public Result<Void> assignMenus(@PathVariable Long id, @Valid @RequestBody AssignMenuDTO dto) {
        tenantRoleService.assignMenus(id, dto);
        return Result.success();
    }

    @Operation(summary = "分配角色给用户")
    @PreAuthorize("@perm.has('tenant:role:perm')")
    @AuditLog(module = "角色", value = "分配角色给用户", type = OperationType.UPDATE)
    @PostMapping("/v1/users/{userId}/roles/{roleId}")
    public Result<Void> assignRoleToUser(@PathVariable Long userId, @PathVariable Long roleId) {
        tenantRoleService.assignRoleToUser(userId, roleId);
        return Result.success();
    }
}
