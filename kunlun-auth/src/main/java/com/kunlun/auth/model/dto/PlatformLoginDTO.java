package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台登录入参 — account + password（hotfix08：username 改 account，与租户统一模型）
 *
 * account = 邮箱或手机号，sys_user 全局唯一
 */
@Data
public class PlatformLoginDTO {

    /** 账号 — 邮箱或手机号（全局唯一） */
    @NotBlank(message = "账号不能为空")
    private String account;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
