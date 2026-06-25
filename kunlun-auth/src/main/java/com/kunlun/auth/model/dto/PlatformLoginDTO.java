package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 平台登录入参 — sys_user.username 全局唯一，无需 tenantCode */
@Data
public class PlatformLoginDTO {

    /** 用户名 — 不能为空（平台全局唯一） */
    @NotBlank(message = "用户名不能为空")
    private String username;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
