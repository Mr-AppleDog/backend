package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册入参（hotfix08：account 模型）
 *
 * ⚠️ account = phone 或 email（至少一个必填，作登录标识，全局唯一）
 *    username 仍必填（显示名），但可重复（不查重、不唯一）
 *    「phone/email 至少一个」在 Service 层 BizAssert 校验（注解难表达"至少一个"）
 *
 * ⚠️ phone/email 均允许空（^$ 分支）以支持"只填一个"：
 *    @Email 对空串校验失败（仅跳过 null），无法表达"可选"，故 email 也用 @Pattern 允许空或合法邮箱
 */
@Data
public class RegisterDTO {

    /** 用户名 — 显示名，可重复（不参与登录） */
    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 20, message = "用户名长度必须在3-20之间")
    private String username;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;

    /** 姓名 — 不能为空 */
    @NotBlank(message = "姓名不能为空")
    private String realName;

    /** 手机号 — 可选（但与 email 至少一个必填，作 account）；空或合法手机号 */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 邮箱 — 可选（但与 phone 至少一个必填，作 account）；空或合法邮箱 */
    @Pattern(regexp = "^$|^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$", message = "邮箱格式不正确")
    private String email;
}
