package com.kunlun.base.controller.v1;

import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantRegisterDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.base.service.TenantService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 租户管理接口 — 平台管理员专用
 *
 * ⚠️ sys_tenant 是 IGNORE_TENANT_TABLE → 不受租户隔离 → 平台管理员能看到所有租户
 * ⚠️ 不提供"删除"接口 → 租户停用走 suspend（逻辑停用、数据保留可恢复）
 *
 * ⚠️ API 规范：资源复数 tenants；写入统一 POST；更新 /update 结尾
 * ⚠️ 三 realm 地基：接口级 @PreAuthorize("@perm.has('platform:tenant:...')")，平台域权限码（超管通配）
 *   register 不加 @PreAuthorize（permitAll 白名单，未登录可自助注册）
 */
@Tag(name = "租户管理", description = "平台管理员创建/管理租户")
@RestController
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;

    @Operation(summary = "创建租户")
    @PreAuthorize("@perm.has('platform:tenant:create')")
    @AuditLog(module = "租户", value = "创建租户", type = OperationType.INSERT)
    @PostMapping("/v1/tenants")
    public Result<Long> createTenant(@Valid @RequestBody TenantCreateDTO dto) {
        return Result.success(tenantService.createTenant(dto));
    }

    @Operation(summary = "租户自助注册（建租户+初始化管理员）")
    @AuditLog(module = "租户", value = "租户注册", type = OperationType.INSERT)
    @PostMapping("/v1/tenants/register")
    public Result<Long> registerTenant(@Valid @RequestBody TenantRegisterDTO dto) {
        return Result.success(tenantService.registerTenant(dto));
    }

    @Operation(summary = "更新租户")
    @PreAuthorize("@perm.has('platform:tenant:update')")
    @AuditLog(module = "租户", value = "更新租户", type = OperationType.UPDATE)
    @PostMapping("/v1/tenants/{id}/update")
    public Result<Void> updateTenant(@PathVariable Long id, @Valid @RequestBody TenantUpdateDTO dto) {
        dto.setId(id);   // 路径 id 设进 DTO（规范10 单资源用 {id}，service 仍用 dto.id）
        tenantService.updateTenant(dto);
        return Result.success();
    }

    @Operation(summary = "暂停租户")
    @PreAuthorize("@perm.has('platform:tenant:suspend')")
    @AuditLog(module = "租户", value = "暂停租户", type = OperationType.UPDATE)
    @PostMapping("/v1/tenants/{id}/suspend")
    public Result<Void> suspendTenant(@PathVariable Long id) {
        tenantService.suspendTenant(id);
        return Result.success();
    }

    @Operation(summary = "恢复租户")
    @PreAuthorize("@perm.has('platform:tenant:resume')")
    @AuditLog(module = "租户", value = "恢复租户", type = OperationType.UPDATE)
    @PostMapping("/v1/tenants/{id}/resume")
    public Result<Void> resumeTenant(@PathVariable Long id) {
        tenantService.resumeTenant(id);
        return Result.success();
    }

    @Operation(summary = "查询租户详情")
    @PreAuthorize("@perm.hasAny('platform:tenant:read', 'tenant:tenant:read')")
    @GetMapping("/v1/tenants/{id}")
    public Result<TenantVO> getTenant(@PathVariable Long id) {
        return Result.success(tenantService.getTenantDetail(id));
    }

    @Operation(summary = "分页查询租户列表")
    @PreAuthorize("@perm.hasAny('platform:tenant:list', 'tenant:tenant:list')")
    @GetMapping("/v1/tenants/list")
    public Result<PageResult<TenantVO>> listTenants(TenantCriteria criteria,
                                                     @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                                     @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(tenantService.listTenants(criteria, pageNum, pageSize));
    }
}
