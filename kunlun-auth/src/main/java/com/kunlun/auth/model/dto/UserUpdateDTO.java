package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 用户更新入参 — 管理员编辑用户（不含密码，密码重置走单独接口）
 *
 * 校验注解放在 dto（操作入参），entity 不放校验（规则：entity 是纯持久化模型）
 */
@Data
public class UserUpdateDTO {

    /** 姓名 */
    private String realName;

    /** 手机号 — 格式校验（允许空串表示不修改） */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 邮箱 — 格式校验 */
    @Email(message = "邮箱格式不正确")
    private String email;

    /** 状态：0正常 1禁用 */
    private Integer status;
}
