package com.kunlun.base.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户自助注册入参 — 公开接口（未登录）→ 校验要严（防滥用）
 *
 * ⚠️ 不含 planId：注册时不选套餐（注册只建租户+管理员，套餐登录后选购）
 * ⚠️ 不含验证码：本步留后（聚焦核心闭环），将来加短信验证码字段
 * ⚠️ 手机号即账号：adminPhone 既是管理员手机号、也是登录账号（base 侧赋给 TenantInitDTO.username）
 */
@Data
public class TenantRegisterDTO {

    // ===== 租户信息 =====

    /** 租户名称 */
    @NotBlank(message = "租户名称不能为空")
    @Size(max = 100, message = "租户名称最长100字符")
    private String tenantName;

    /** 租户编码 — 全局唯一，大写字母开头 */
    @NotBlank(message = "租户编码不能为空")
    @Size(min = 2, max = 50, message = "租户编码长度2-50字符")
    @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "租户编码必须大写字母开头，只含大写字母/数字/下划线")
    private String tenantCode;

    /** 联系人姓名 */
    @NotBlank(message = "联系人不能为空")
    @Size(max = 50, message = "联系人最长50字符")
    private String contactName;

    /** 联系人电话 */
    @NotBlank(message = "联系电话不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "联系电话格式不正确")
    private String contactPhone;

    // ===== 管理员账号信息 =====

    /** 管理员手机号 — 即登录账号（租户内唯一） */
    @NotBlank(message = "管理员手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "管理员手机号格式不正确")
    private String adminPhone;

    /** 管理员初始密码 — auth 侧 BCrypt 加密 */
    @NotBlank(message = "管理员密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度5-20")
    private String adminPassword;

    /** 管理员姓名 */
    @NotBlank(message = "管理员姓名不能为空")
    @Size(max = 50, message = "管理员姓名最长50字符")
    private String adminRealName;

    /** 管理员邮箱（可选） */
    @Email(message = "管理员邮箱格式不正确")
    private String adminEmail;
}
