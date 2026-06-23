package com.kunlun.base.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户创建 DTO — 平台管理员创建新租户
 *
 * ⚠️ 所有校验注解都有中文 message → 校验失败时前端能看到具体提示
 */
@Data
public class TenantCreateDTO {

    /** 租户名称 — 如"清华大学" */
    @NotBlank(message = "租户名称不能为空")
    @Size(max = 100, message = "租户名称最长100字符")
    private String tenantName;

    /** 租户编码 — 如"TSINGHUA"，全局唯一 */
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

    /** 自定义域名（可选） */
    private String domain;

    /** 许可证类型 — 0=试用 1=标准 2=高级（默认试用） */
    private Integer licenseType;

    /** 套餐ID（可选）— 指定套餐时从套餐继承 licenseType/maxUsers/时长（步骤21） */
    private Long planId;

    /** 用户配额（默认100） */
    private Integer maxUsers;

    /** 组织层级配额（默认3） */
    private Integer maxOrgDepth;

    /** 备注 */
    private String remark;
}
