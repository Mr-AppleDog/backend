package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 角色创建入参 — 加校验注解（步骤15的校验框架生效）
 *
 * ⚠️ roleName 和 roleCode 的区别：
 *   roleName → 展示名称 → 用户看的 → 如"管理员"
 *   roleCode → 编码标识 → 程序用的 → 如"ADMIN" → 唯一约束
 */
@Data
public class RoleCreateDTO {

    /** 角色名称 — 不能为空 */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称最多50字符")
    private String roleName;

    /** 角色编码 — 不能为空，只允许字母数字下划线 */
    @NotBlank(message = "角色编码不能为空")
    @Size(min = 2, max = 50, message = "角色编码长度必须在2-50之间")
    @jakarta.validation.constraints.Pattern(regexp = "^[A-Z_]+$", message = "角色编码只允许大写字母和下划线")
    private String roleCode;

    /** 备注 — 可选 */
    private String remark;
}
