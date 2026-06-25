package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台角色创建入参 — 同构 RoleCreateDTO
 *
 * ⚠️ roleName → 展示名称；roleCode → 编码标识（平台全局唯一）
 */
@Data
public class SysRoleCreateDTO {

    /** 角色名称 — 不能为空 */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称最多50字符")
    private String roleName;

    /** 角色编码 — 不能为空，只允许大写字母和下划线（平台全局唯一） */
    @NotBlank(message = "角色编码不能为空")
    @Size(min = 2, max = 50, message = "角色编码长度必须在2-50之间")
    @jakarta.validation.constraints.Pattern(regexp = "^[A-Z_]+$", message = "角色编码只允许大写字母和下划线")
    private String roleCode;

    /** 备注 — 可选 */
    private String remark;
}
