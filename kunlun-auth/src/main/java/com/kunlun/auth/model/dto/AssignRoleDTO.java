package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 用户分配角色入参 — 用户ID + 角色ID（单条分配）
 *
 * ⚠️ 为什么是单条分配而不是批量？
 *   → 渐进式开发 → 先做单条 → 够用
 *   → 批量分配将来可加（传 userId + roleIds 列表 → 批量插入 UserRole）
 *   → 但现在先简单 → 一个用户加一个角色 → 逐步加
 */
@Data
public class AssignRoleDTO {

    /** 用户ID — 必须传 */
    @NotNull(message = "用户ID不能为null")
    private Long userId;

    /** 角色ID — 必须传 */
    @NotNull(message = "角色ID不能为null")
    private Long roleId;
}
