package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 注册入参 — 加校验注解 */
@Data
public class RegisterDTO {

    /** 用户名 — 不能为空，长度3-20，只允许字母数字下划线 */
    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 20, message = "用户名长度必须在3-20之间")
    @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只允许字母数字下划线")
    private String username;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;

    /** 姓名 — 不能为空 */
    @NotBlank(message = "姓名不能为空")
    private String realName;

    /** 手机号 — 可选，但如果传了要符合格式 */
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 邮箱 — 可选，但如果传了要符合格式 */
    @Email(message = "邮箱格式不正确")
    private String email;
}
