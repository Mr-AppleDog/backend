package com.kunlun.auth.controller.rpc;

import com.kunlun.auth.api.TenantInitApi;
import com.kunlun.auth.api.dto.TenantInitDTO;
import com.kunlun.auth.service.TenantInitService;
import com.kunlun.common.core.response.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口 — 供 base 通过 Feign 调用（不走认证）
 *
 * ⚠️ implements TenantInitApi（继承式契约）：
 *   @PostMapping("/internal/tenant/init") 从 TenantInitApi 继承，不重写
 *   → 与 base 侧 AuthFeignClient 单一定义路径、不漂移
 *
 * ⚠️ controller.rpc 子包 + /internal/** 路径（CLAUDE.md 规则8：RPC 不参与 v1 版本管理）
 * ⚠️ auth 的 SecurityConfig 已 permitAll("/internal/**") → 无需 token（开通时无登录）
 * ⚠️ 不对外暴露给前端（仅服务间调用）
 */
@Tag(name = "内部接口", description = "服务间 Feign 调用，不对外")
@RestController
@RequiredArgsConstructor
public class TenantInitController implements TenantInitApi {

    private final TenantInitService tenantInitService;

    @Operation(summary = "初始化租户管理员")
    @Override
    public Result<Long> initTenant(@RequestBody TenantInitDTO dto) {
        return Result.success(tenantInitService.initTenant(dto));
    }
}
