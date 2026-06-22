package com.kunlun.auth.controller;

import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.AssignRoleDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.service.RoleService;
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
@RequestMapping("/role")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @Operation(summary = "创建角色")
    @AuditLog(module = "角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping
    public Result<Long> createRole(@Valid @RequestBody RoleCreateDTO dto) {
        return Result.success(roleService.createRole(dto));
    }

    @Operation(summary = "查询角色详情")
    @GetMapping("/{id}")
    public Result<Role> getRole(@PathVariable Long id) {
        return Result.success(roleService.getById(id));
    }

    @Operation(summary = "查询角色列表")
    @GetMapping("/list")
    public Result<List<Role>> listRoles() {
        return Result.success(roleService.list());
    }

    @Operation(summary = "分配菜单给角色")
    @AuditLog(module = "角色", value = "分配菜单给角色", type = OperationType.UPDATE)
    @PostMapping("/assignMenus")
    public Result<Void> assignMenus(@Valid @RequestBody AssignMenuDTO dto) {
        roleService.assignMenus(dto);
        return Result.success();
    }

    @Operation(summary = "分配角色给用户")
    @AuditLog(module = "角色", value = "分配角色给用户", type = OperationType.UPDATE)
    @PostMapping("/assignUser")
    public Result<Void> assignRoleToUser(@Valid @RequestBody AssignRoleDTO dto) {
        roleService.assignRoleToUser(dto.getUserId(), dto.getRoleId());
        return Result.success();
    }
}
