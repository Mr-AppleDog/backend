package com.kunlun.auth.controller.v1;

import com.kunlun.auth.mapper.SysRoleMenuMapper;
import com.kunlun.auth.model.criteria.SysRoleMenuCriteria;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.SysRoleCreateDTO;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.SysRoleMenu;
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 平台角色管理 — /v1/platform/roles/**，权限码 platform:role:*
 *
 * ⚠️ 规则8：方法写全路径（含 /v1/platform 前缀），类上不抽 @RequestMapping
 * ⚠️ 同构 RoleController（租户域），路径前缀 /v1/platform，权限码 platform:role:*
 * ⚠️ getRoleMenuIds 直连 SysRoleMenuMapper 查 sys_role_menu（B 简化：不建 SysRoleMenuService）
 */
@Tag(name = "平台角色管理", description = "平台角色 CRUD / 分配菜单")
@RestController
@RequiredArgsConstructor
public class PlatformRoleController {

    private final SysRoleService sysRoleService;
    private final SysRoleMenuMapper sysRoleMenuMapper;

    @Operation(summary = "创建平台角色")
    @PreAuthorize("@perm.has('platform:role:add')")
    @AuditLog(module = "平台角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping("/v1/platform/roles")
    public Result<Long> createRole(@Valid @RequestBody SysRoleCreateDTO dto) {
        return Result.success(sysRoleService.createRole(dto));
    }

    @Operation(summary = "更新平台角色")
    @PreAuthorize("@perm.has('platform:role:edit')")
    @PostMapping("/v1/platform/roles/{id}/update")
    public Result<Void> updateRole(@PathVariable Long id, @Valid @RequestBody SysRoleCreateDTO dto) {
        sysRoleService.updateRole(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除平台角色")
    @PreAuthorize("@perm.has('platform:role:del')")
    @PostMapping("/v1/platform/roles/{id}/delete")
    public Result<Void> deleteRole(@PathVariable Long id) {
        sysRoleService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "平台角色列表")
    @PreAuthorize("@perm.has('platform:role:list')")
    @GetMapping("/v1/platform/roles/list")
    public Result<List<SysRole>> listRoles() {
        return Result.success(sysRoleService.list());
    }

    @Operation(summary = "平台角色已分配菜单ID")
    @PreAuthorize("@perm.has('platform:role:read')")
    @GetMapping("/v1/platform/roles/{id}/menus")
    public Result<List<Long>> getRoleMenuIds(@PathVariable Long id) {
        // 查平台角色已分配的菜单ID → sys_role_menu
        SysRoleMenuCriteria criteria = new SysRoleMenuCriteria();
        criteria.setRoleId(id);
        List<SysRoleMenu> list = sysRoleMenuMapper.selectList(QueryBuilder.build(criteria));
        return Result.success(list.stream().map(SysRoleMenu::getMenuId).toList());
    }

    @Operation(summary = "分配菜单给平台角色")
    @PreAuthorize("@perm.has('platform:role:perm')")
    @AuditLog(module = "平台角色", value = "分配菜单给角色", type = OperationType.UPDATE)
    @PostMapping("/v1/platform/roles/{id}/assign-menus")
    public Result<Void> assignMenus(@PathVariable Long id, @Valid @RequestBody AssignMenuDTO dto) {
        sysRoleService.assignMenus(id, dto);
        return Result.success();
    }
}
