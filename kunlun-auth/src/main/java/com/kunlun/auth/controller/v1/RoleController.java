package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.criteria.RoleMenuCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.AssignRoleDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.converter.RoleConverter;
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
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色管理接口 — CRUD + 分配菜单 + 分配用户
 */
@Tag(name = "角色管理", description = "角色 CRUD / 分配菜单 / 分配用户")
@RestController
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;
    private final RoleMenuService roleMenuService;

    @Operation(summary = "创建角色")
    @AuditLog(module = "角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping("/v1/role")
    public Result<Long> createRole(@Valid @RequestBody RoleCreateDTO dto) {
        return Result.success(roleService.createRole(dto));
    }

    @Operation(summary = "更新角色")
    @AuditLog(module = "角色", value = "更新角色", type = OperationType.UPDATE)
    @PutMapping("/v1/role/{id}")
    public Result<Void> updateRole(@PathVariable Long id, @Valid @RequestBody RoleCreateDTO dto) {
        // Converter 同名字段拷贝，路径参数 id 由 Controller 补（规则7）
        Role role = RoleConverter.INSTANCE.toEntity(dto);
        role.setId(id);
        roleService.updateById(role);
        return Result.success();
    }

    @Operation(summary = "删除角色")
    @AuditLog(module = "角色", value = "删除角色", type = OperationType.DELETE)
    @DeleteMapping("/v1/role/{id}")
    public Result<Void> deleteRole(@PathVariable Long id) {
        roleService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询角色详情")
    @GetMapping("/v1/role/{id}")
    public Result<Role> getRole(@PathVariable Long id) {
        return Result.success(roleService.getById(id));
    }

    @Operation(summary = "查询角色列表")
    @GetMapping("/v1/role/list")
    public Result<List<Role>> listRoles() {
        return Result.success(roleService.list());
    }

    @Operation(summary = "获取角色已分配的菜单ID列表")
    @GetMapping("/v1/role/{id}/menus")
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
    @AuditLog(module = "角色", value = "分配菜单给角色", type = OperationType.UPDATE)
    @PostMapping("/v1/role/assignMenus")
    public Result<Void> assignMenus(@Valid @RequestBody AssignMenuDTO dto) {
        roleService.assignMenus(dto);
        return Result.success();
    }

    @Operation(summary = "分配角色给用户")
    @AuditLog(module = "角色", value = "分配角色给用户", type = OperationType.UPDATE)
    @PostMapping("/v1/role/assignUser")
    public Result<Void> assignRoleToUser(@Valid @RequestBody AssignRoleDTO dto) {
        roleService.assignRoleToUser(dto.getUserId(), dto.getRoleId());
        return Result.success();
    }
}
