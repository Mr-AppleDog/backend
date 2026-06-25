package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.TenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户角色实体 — extends TenantEntity（自动拥有 id/tenantId/审计字段/isDeleted）
 *
 * 只声明角色特有字段：roleName/roleCode/status/remark
 * BaseEntity 提供：id/tenantId/createBy/createByName/createTime/updateBy/updateByName/updateTime/isDeleted
 *
 * ⚠️ roleCode 是角色编码（如 ADMIN/TEACHER/STUDENT）→ 租户内唯一 → 唯一约束
 * ⚠️ roleName 是角色名称（如 管理员/教师/学生）→ 展示用 → 可修改
 *
 * @TableName("tenant_role") → B SQL 分池改名后
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tenant_role")
public class TenantRole extends TenantEntity {

    /** 角色名称 — 展示用（如：管理员、教师、学生） */
    private String roleName;

    /** 角色编码 — 标识用（如：ADMIN、TEACHER、STUDENT），租户内唯一 */
    private String roleCode;

    /** 状态：0正常 1禁用 */
    private Integer status;

    /** 备注 */
    private String remark;
}
