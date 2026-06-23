package com.kunlun.auth.service;

import com.kunlun.auth.api.dto.TenantInitDTO;

/**
 * 租户管理员初始化 — 开通流程的 auth 侧
 *
 * 被 base 通过 Feign 调用（POST /internal/tenant/init），无登录上下文 → 用入参 tenantId 显式 set
 */
public interface TenantInitService {

    /** 初始化租户管理员 — 建 user + ADMIN 角色 + 复制菜单模板 + 分配。返回管理员 userId */
    Long initTenant(TenantInitDTO dto);
}
