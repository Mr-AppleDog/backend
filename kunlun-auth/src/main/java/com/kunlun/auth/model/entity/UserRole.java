package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户-角色关联实体 — extends BaseEntity
 *
 * 多对多中间表 → 一个用户可以拥有多个角色 → 一个角色可以分配给多个用户
 *
 * ⚠️ 关联表也继承 BaseEntity → 审计字段记录"谁分配了这个关联"
 *   → 知道"张三的角色是在什么时候由谁分配的" → 审计合规
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user_role")
public class UserRole extends BaseEntity {

    /** 用户ID */
    private Long userId;

    /** 角色ID */
    private Long roleId;
}
