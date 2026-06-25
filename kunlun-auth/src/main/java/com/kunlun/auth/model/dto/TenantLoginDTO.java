package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户登录入参 — username + password + tenantCode
 *
 * ⚠️ tenantCode 必填：tenant_user 是 (tenant_id, username) 唯一，
 *    单 username 跨租户重名 → 必须带 tenantCode 定位租户 → (tenantId, username) 精确查
 */
@Data
public class TenantLoginDTO {

    /** 租户编码 — 不能为空（定位租户，tenant_user 按 (tenantId, username) 唯一） */
    @NotBlank(message = "租户编码不能为空")
    private String tenantCode;

    /** 用户名 — 不能为空 */
    @NotBlank(message = "用户名不能为空")
    private String username;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
