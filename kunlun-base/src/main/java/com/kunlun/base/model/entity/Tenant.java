package com.kunlun.base.model.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.base.enums.LicenseType;
import com.kunlun.base.enums.TenantStatus;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 租户实体 — SaaS 多租户的核心表
 *
 * ⚠️ 为什么 Tenant extends BaseEntity 但没有 tenantId 字段？
 *   sys_tenant 是"定义租户"的表 → 它的 id 就是其他表里用的 tenant_id 值
 *   → 如果 sys_tenant 也被租户拦截 → "租户隔离自己" → 没意义
 *   → MybatisConstant.IGNORE_TENANT_TABLE = "sys_tenant" → 租户拦截器跳过此表
 *   → 平台管理员(SUPER_TENANT_ID=0)能看到所有租户 → 这才对
 *
 * ⚠️ BaseEntity 的 tenantId 字段 → 在 Tenant 上用 @TableField(exist = false) 排除
 *   → 不会映射到数据库列 → 数据库表没有 tenant_id → 拦截器也不会给此表加 WHERE
 *
 * ⚠️ 字段设计原则：
 *   - 租户编码 tenantCode → 全局唯一（不同学校不能重名）
 *   - 配额(maxUsers/maxOrgDepth) → 直接放字段，不单独建 quota 表（当前只有2个配额值）
 *   - 许可证类型 licenseType → 用枚举值(TINYINT)，不建外键表（只有3个等级）
 *   - 状态 status → 用枚举值(TINYINT)：0=正常 1=暂停 2=过期
 *   - 过期时间 expireTime → DateTime，到期后自动标记 EXPIRED
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_tenant")
public class Tenant extends BaseEntity {

    /** 租户名称 — "清华大学"、"北京大学" */
    private String tenantName;

    /** 租户编码 — "TSINGHUA"、"PKU"，全局唯一 */
    private String tenantCode;

    /** 联系人姓名 — 租户管理员 */
    private String contactName;

    /** 联系人电话 */
    private String contactPhone;

    /** 自定义域名 — 如 tsinghua.kunlun.com（可选，用于 SaaS 路由） */
    private String domain;

    /** 许可证类型 — 0=试用 1=标准 2=高级（对应 LicenseType 枚举） */
    private Integer licenseType;

    /** 套餐ID — 关联 sys_plan.id（步骤21）→ 租户的能力边界由套餐决定 */
    private Long planId;

    /** 租户状态 — 0=正常 1=暂停 2=过期（对应 TenantStatus 枚举） */
    private Integer status;

    /** 过期时间 — 许可证到期日期 */
    private LocalDateTime expireTime;

    /** 用户配额 — 最大用户数 */
    private Integer maxUsers;

    /** 组织层级配额 — 最大组织深度（学校→院系→班级=3） */
    private Integer maxOrgDepth;

    /** 租户 Logo URL */
    private String logo;

    /** 备注 */
    private String remark;

    /**
     * ⚠️ BaseEntity 的 tenantId 字段 → 在 Tenant 上排除
     * sys_tenant 表不需要 tenant_id 列 → 它本身就是定义 tenant_id 的表
     */
    @TableField(exist = false)
    private Long tenantId;
}
