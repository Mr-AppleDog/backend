package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.criteria.TenantUserCriteria;
import com.kunlun.auth.model.dto.AssignRolesDTO;
import com.kunlun.auth.model.dto.ResetPasswordDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.TenantUser;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.auth.service.TenantRoleService;
import com.kunlun.auth.service.TenantUserService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.security.context.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户接口 — 列表查询 / 当前用户信息
 *
 * ⚠️ API 规范：资源复数 users；当前用户用 /me（规范10 唯一标识）
 * ⚠️ 三 realm 地基：接口级 @PreAuthorize("@perm.has('tenant:...')")，租户域权限码（超管由 @perm 通配放行）
 */
@Tag(name = "用户", description = "用户管理")
@RestController
@RequiredArgsConstructor
public class UserController {

    private final TenantUserService tenantUserService;
    private final TenantRoleService tenantRoleService;

    @Operation(summary = "用户列表查询")
    @PreAuthorize("@perm.has('tenant:user:list')")
    @GetMapping("/v1/users/list")
    public Result<PageResult<TenantUser>> listUsers(TenantUserCriteria criteria,
                                               @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                               @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(tenantUserService.listUsers(criteria, pageNum, pageSize));
    }

    @Operation(summary = "获取当前用户信息 — 用户+角色+权限")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/v1/users/me")
    public Result<UserInfoVO> getUserInfo() {
        Long userId = SecurityUtils.getUserId();
        return Result.success(tenantUserService.getUserInfo(userId));
    }

    @Operation(summary = "用户详情")
    @PreAuthorize("@perm.has('tenant:user:read')")
    @GetMapping("/v1/users/{id}")
    public Result<TenantUser> getUser(@PathVariable Long id) {
        return Result.success(tenantUserService.getById(id));
    }

    @Operation(summary = "更新用户")
    @PreAuthorize("@perm.has('tenant:user:edit')")
    @PostMapping("/v1/users/{id}/update")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody UserUpdateDTO dto) {
        tenantUserService.updateUser(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除用户")
    @PreAuthorize("@perm.has('tenant:user:del')")
    @PostMapping("/v1/users/{id}/delete")
    public Result<Void> deleteUser(@PathVariable Long id) {
        tenantUserService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询用户已分配的角色ID列表")
    @PreAuthorize("@perm.has('tenant:user:read')")
    @GetMapping("/v1/users/{id}/roles")
    public Result<List<Long>> getUserRoleIds(@PathVariable Long id) {
        return Result.success(tenantRoleService.getUserRoles(id).stream()
                .map(TenantRole::getId)
                .toList());
    }

    @Operation(summary = "给用户分配角色（批量、全量覆盖）")
    @PreAuthorize("@perm.has('tenant:user:role')")
    @PostMapping("/v1/users/{id}/assign-roles")
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesDTO dto) {
        tenantUserService.assignRoles(id, dto.getRoleIds());
        return Result.success();
    }

    @Operation(summary = "重置用户密码")
    @PreAuthorize("@perm.has('tenant:user:role')")
    @PostMapping("/v1/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordDTO dto) {
        tenantUserService.resetPassword(id, dto.getNewPassword());
        return Result.success();
    }
}
