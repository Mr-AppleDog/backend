package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色实体 — extends BaseEntity（自动拥有 id/tenantId/审计字段/isDeleted）
 *
 * 只声明角色特有字段：roleName/roleCode/status/remark
 * BaseEntity 提供：id/tenantId/createBy/createByName/createTime/updateBy/updateByName/updateTime/isDeleted
 *
 * ⚠️ roleCode 是角色编码（如 ADMIN/TEACHER/STUDENT）→ 租户内唯一 → 唯一约束
 * ⚠️ roleName 是角色名称（如 管理员/教师/学生）→ 展示用 → 可修改
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class Role extends BaseEntity {

    /** 角色名称 — 展示用（如：管理员、教师、学生） */
    private String roleName;

    /** 角色编码 — 标识用（如：ADMIN、TEACHER、STUDENT），租户内唯一 */
    private String roleCode;

    /** 状态：0正常 1禁用 */
    private Integer status;

    /** 备注 */
    private String remark;
}
