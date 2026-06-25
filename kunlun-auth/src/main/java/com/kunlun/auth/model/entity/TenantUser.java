package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kunlun.common.mybatis.entity.TenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户用户实体 — extends TenantEntity（自动拥有 id/tenantId/审计字段/isDeleted）
 *
 * 只声明"业务字段"（用户特有的）：username/password/realName/...
 * 审计字段（createBy/createTime/...）由 BaseEntity 提供 → 不重复写
 *
 * @TableName("tenant_user") → 对应数据库表名（A-2 已改）
 * @EqualsAndHashCode(callSuper = true) → 继承 BaseEntity，equals/hashCode 要把父类字段也算上
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tenant_user")
public class TenantUser extends TenantEntity {

    /** 用户名（租户内唯一） */
    private String username;

    /** 密码（BCrypt 加密存储） */
    @JsonIgnore                       // ⚠️ 返回前端时不序列化密码，避免泄露
    private String password;

    /** 姓名 */
    private String realName;

    /** 手机号 */
    private String phone;

    /** 邮箱 */
    private String email;

    /** 状态：0正常 1禁用 */
    private Integer status;
}
