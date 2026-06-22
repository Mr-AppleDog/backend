package com.kunlun.base.model.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户更新 DTO — 平台管理员修改租户信息
 *
 * ⚠️ 更新时 tenantCode 不可改（租户编码是全局唯一标识 → 改编码会破坏引用关系）
 * ⚠️ 只改可变字段：名称/联系人/配额/许可证类型/状态/域名/备注
 */
@Data
public class TenantUpdateDTO {

    /** 租户ID — 必传 */
    @NotNull(message = "租户ID不能为空")
    private Long id;

    /** 租户名称 */
    @Size(max = 100, message = "租户名称最长100字符")
    private String tenantName;

    /** 联系人姓名 */
    @Size(max = 50, message = "联系人最长50字符")
    private String contactName;

    /** 联系人电话 */
    @Size(max = 20, message = "联系电话最长20字符")
    private String contactPhone;

    /** 自定义域名 */
    private String domain;

    /** 许可证类型 */
    private Integer licenseType;

    /** 租户状态 */
    private Integer status;

    /** 用户配额 */
    private Integer maxUsers;

    /** 组织层级配额 */
    private Integer maxOrgDepth;

    /** 过期时间 — JSON 格式 yyyy-MM-dd HH:mm:ss */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireTime;

    /** 备注 */
    private String remark;

    /** 租户 Logo URL */
    private String logo;
}
