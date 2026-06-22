package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 角色分配菜单入参 — 角色ID + 菜单ID列表
 *
 * ⚠️ menuIds 可以是空列表 → 表示"清空角色的所有菜单权限"
 *   → 不加 @NotEmpty → 允许空列表 → 全量替换时传空列表 = 清空
 */
@Data
public class AssignMenuDTO {

    /** 角色ID — 必须传 */
    @NotNull(message = "角色ID不能为null")
    private Long roleId;

    /** 菜单ID列表 — 全量替换，空列表=清空权限 */
    private List<Long> menuIds;
}
