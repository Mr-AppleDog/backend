package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.dto.AssignRolesDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.ResetPasswordDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.service.SysUserService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.mybatis.constant.MybatisConstant;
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
 * 平台用户管理 — /v1/platform/users/**，权限码 platform:user:*
 *
 * ⚠️ 规则8：方法写全路径（含 /v1/platform 前缀），类上不抽 @RequestMapping
 * ⚠️ 同构 UserController（租户域 /v1/users），改路径前缀 + 权限码前缀 + Service（SysUserService 查 sys_user）
 * ⚠️ 平台超管走 @perm 通配放行（不依赖 platform:user:* 码值）；非超管平台用户未来按码命中（G 阶段补菜单项）
 */
@Tag(name = "平台用户管理", description = "平台用户 CRUD / 分配角色 / 重置密码")
@RestController
@RequiredArgsConstructor
public class PlatformUserController {

    private final SysUserService sysUserService;

    @Operation(summary = "平台用户列表查询")
    @PreAuthorize("@perm.has('platform:user:list')")
    @GetMapping("/v1/platform/users/list")
    public Result<PageResult<SysUser>> listUsers(SysUserCriteria criteria,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(sysUserService.listUsers(criteria, pageNum, pageSize));
    }

    @Operation(summary = "平台用户详情")
    @PreAuthorize("@perm.has('platform:user:read')")
    @GetMapping("/v1/platform/users/{id}")
    public Result<SysUser> getUser(@PathVariable Long id) {
        return Result.success(sysUserService.getById(id));
    }

    @Operation(summary = "创建平台用户")
    @PreAuthorize("@perm.has('platform:user:add')")
    @PostMapping("/v1/platform/users")
    public Result<Long> createUser(@Valid @RequestBody RegisterDTO dto) {
        return Result.success(sysUserService.createUser(dto));
    }

    @Operation(summary = "更新平台用户")
    @PreAuthorize("@perm.has('platform:user:edit')")
    @PostMapping("/v1/platform/users/{id}/update")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody UserUpdateDTO dto) {
        sysUserService.updateUser(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除平台用户")
    @PreAuthorize("@perm.has('platform:user:del')")
    @PostMapping("/v1/platform/users/{id}/delete")
    public Result<Void> deleteUser(@PathVariable Long id) {
        sysUserService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询平台用户已分配的角色ID列表")
    @PreAuthorize("@perm.has('platform:user:read')")
    @GetMapping("/v1/platform/users/{id}/roles")
    public Result<List<Long>> getUserRoleIds(@PathVariable Long id) {
        return Result.success(sysUserService.getRoleIds(id));
    }

    @Operation(summary = "给平台用户分配角色（批量、全量覆盖）")
    @PreAuthorize("@perm.has('platform:user:role')")
    @PostMapping("/v1/platform/users/{id}/assign-roles")
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesDTO dto) {
        sysUserService.assignRoles(id, dto.getRoleIds());
        return Result.success();
    }

    @Operation(summary = "重置平台用户密码")
    @PreAuthorize("@perm.has('platform:user:role')")
    @PostMapping("/v1/platform/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordDTO dto) {
        sysUserService.resetPassword(id, dto.getNewPassword());
        return Result.success();
    }
}
