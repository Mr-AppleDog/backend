package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户登录入参 — account + password（hotfix08：去 tenantCode，改 account 全局唯一登录）
 *
 * ⚠️ account = 邮箱或手机号，跨 sys_user+tenant_user 全局唯一 → 不再需要 tenantCode 定位租户
 *    后端按 account 格式判断查 phone/email，命中 tenant_user 取 tenantId
 */
@Data
public class TenantLoginDTO {

    /** 账号 — 邮箱或手机号（全局唯一，定位用户+租户） */
    @NotBlank(message = "账号不能为空")
    private String account;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
