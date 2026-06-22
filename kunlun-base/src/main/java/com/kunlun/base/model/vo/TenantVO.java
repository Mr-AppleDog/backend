package com.kunlun.base.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户输出 VO — 给前端看的租户信息
 *
 * ⚠️ 无校验注解（VO 是输出，不需要校验）
 * ⚠️ 不暴露审计字段（前端不需要 createBy/updateBy 等）
 */
@Data
public class TenantVO {

    private Long id;
    private String tenantName;
    private String tenantCode;
    private String contactName;
    private String contactPhone;
    private String domain;
    private Integer licenseType;
    private Integer status;
    private LocalDateTime expireTime;
    private Integer maxUsers;
    private Integer maxOrgDepth;
    private String logo;
    private String remark;
    private LocalDateTime createTime;
}
