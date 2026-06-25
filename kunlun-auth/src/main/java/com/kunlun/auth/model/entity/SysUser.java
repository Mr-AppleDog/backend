package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台用户实体 — 平台运营方账号（跨租户，无 tenant_id）
 *
 * ⚠️ extends BaseEntity（A-1 拆分后已无 tenantId）→ 不映射 tenant_id 列
 *    sys_user 表无 tenant_id 列 → 必须用无 tenantId 的 BaseEntity，不能 extends TenantEntity
 *
 * ⚠️ 与 User（租户用户，tenant_user 表）的区别：
 *    SysUser：平台用户，无 tenant_id，username 全局唯一，realm=PLATFORM
 *    User：租户用户，有 tenant_id，username 租户内唯一，realm=TENANT
 *
 * 字段与 User 业务字段一致（username/password/realName/phone/email/status），仅无 tenantId
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    /** 用户名 — 平台全局唯一 */
    private String username;

    /** 密码 — BCrypt 加密（密文） */
    @JsonIgnore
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
