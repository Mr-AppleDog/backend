package com.kunlun.base.feign;

import com.kunlun.auth.api.TenantInitApi;
import org.springframework.cloud.openfeign.FeignClient;

/**
 * Auth 服务 Feign 客户端 — base 调 auth 初始化租户管理员
 *
 * ⚠️ extends TenantInitApi（继承式契约）：
 *   不重复写 @PostMapping("/internal/tenant/init") → 从 TenantInitApi 继承
 *   → 路径/入参/返回 和 auth 侧 TenantInitController 单一定义、不漂移
 *
 * ⚠️ url 用配置 ${feign.client.auth.url}（本地直连，Phase 5 后可改服务名+注册中心）
 *
 * ⚠️ FeignContextInterceptor（common-feign）自动透传 userId/userName/tenantId
 *   但注册时无登录上下文 → 透传 null → auth 内部接口不依赖上下文（用入参 tenantId 显式 set）
 */
@FeignClient(name = "kunlun-auth", url = "${feign.client.auth.url}")
public interface AuthFeignClient extends TenantInitApi {

    // initTenant 方法签名继承自 TenantInitApi，无需在此重声明
    // 保留这个空体仅为挂 @FeignClient 注解（Feign 需要具体接口承载客户端注解）
    // 调用方式：authFeignClient.initTenant(dto) → 返回 Result<Long>
}
