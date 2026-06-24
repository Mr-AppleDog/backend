package com.kunlun.auth.model.dto;

import lombok.Data;

import java.util.List;

/**
 * 角色分配菜单入参 — 菜单ID列表（roleId 改路径传 /v1/roles/{id}/assign-menus）
 *
 * ⚠️ menuIds 可以是空列表 → 表示"清空角色的所有菜单权限"
 *   → 不加 @NotEmpty → 允许空列表 → 全量替换时传空列表 = 清空
 */
@Data
public class AssignMenuDTO {

    /** 菜单ID列表 — 全量替换，空列表=清空权限 */
    private List<Long> menuIds;
}
