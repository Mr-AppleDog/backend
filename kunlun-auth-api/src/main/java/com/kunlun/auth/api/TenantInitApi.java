package com.kunlun.auth.api;

import com.kunlun.auth.api.dto.TenantInitDTO;
import com.kunlun.common.core.response.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 租户初始化 Feign 契约 — base 调用方 与 auth 提供方 共用这一份定义
 *
 * ⚠️ 继承式契约（单一事实源）：
 *   base 侧：AuthFeignClient extends TenantInitApi → @FeignClient 继承本接口的 @PostMapping
 *   auth 侧：TenantInitController implements TenantInitApi → @RestController 实现本接口的 @PostMapping
 *   → 调用方与提供方的"路径 + 入参 + 返回"定义在同一处 → 不会漂移
 *
 * ⚠️ 路径 /internal/tenant/init：
 *   RPC 接口走 /internal/**（CLAUDE.md 规则8：controller.rpc 子包 + /internal/**，不参与 v1 版本管理）
 *   auth 的 SecurityConfig 已 permitAll("/internal/**") → 内部接口不走认证（开通时无登录上下文）
 *
 * ⚠️ 本接口不放 @FeignClient 也不放 @RestController —— 它只是"契约声明"
 *   具体身份（客户端/服务端）由实现它的两侧各自加注解决定
 */
public interface TenantInitApi {

    /** 初始化租户管理员 — 建 user + ADMIN 角色 + 复制菜单模板 + 分配。返回管理员 userId */
    @PostMapping("/internal/tenant/init")
    Result<Long> initTenant(@RequestBody TenantInitDTO dto);
}
