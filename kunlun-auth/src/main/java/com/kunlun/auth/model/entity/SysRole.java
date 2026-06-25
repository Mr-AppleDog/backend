package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台角色实体 — 平台域角色（无 tenant_id，role_code 全局唯一）
 * extends BaseEntity（A-1 后无 tenantId）→ 不映射 tenant_id 列
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class SysRole extends BaseEntity {
    /** 角色名称 */
    private String roleName;
    /** 角色编码 — 平台全局唯一（如 super_admin/platform_ops） */
    private String roleCode;
    /** 状态：0正常 1禁用 */
    private Integer status;
    /** 备注 */
    private String remark;
}
