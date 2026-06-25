package com.kunlun.base.constant;

/**
 * 平台域权限码常量 — 管租户/套餐/平台角色用户等平台资源（platform:*）
 *
 * 接口注解引用（SpEL）：
 *   @PreAuthorize("@perm.has(T(com.kunlun.base.constant.BasePermission).TENANT_LIST)")
 *   或直接裸字符串 @perm.has("platform:tenant:list")
 *
 * ⚠️ 归 kunlun-base（规则5：常量跟着模块走）— 供 base 平台域接口 + G 阶段双准入统一引用
 *    现有接口仍用裸字符串，G 阶段统一替换为常量引用（不强制 B 一次换完）
 */
public final class BasePermission {
    // 租户管理（平台）
    public static final String TENANT_LIST    = "platform:tenant:list";
    public static final String TENANT_READ    = "platform:tenant:read";
    public static final String TENANT_ADD     = "platform:tenant:add";
    public static final String TENANT_EDIT    = "platform:tenant:edit";
    public static final String TENANT_DEL     = "platform:tenant:del";
    public static final String TENANT_SUSPEND = "platform:tenant:suspend";
    public static final String TENANT_RESUME  = "platform:tenant:resume";
    // 套餐管理（平台）
    public static final String PLAN_LIST      = "platform:plan:list";
    public static final String PLAN_ADD       = "platform:plan:add";
    public static final String PLAN_EDIT      = "platform:plan:edit";
    public static final String PLAN_DEL       = "platform:plan:del";
    public static final String PLAN_ASSIGN    = "platform:plan:assign";
    // 平台角色/用户管理（platform:role:* / platform:user:*）
    public static final String ROLE_LIST      = "platform:role:list";
    public static final String ROLE_ADD       = "platform:role:add";
    public static final String ROLE_EDIT      = "platform:role:edit";
    public static final String ROLE_DEL       = "platform:role:del";
    public static final String ROLE_PERM      = "platform:role:perm";
    public static final String USER_LIST      = "platform:user:list";
    public static final String USER_ADD       = "platform:user:add";
    public static final String USER_EDIT      = "platform:user:edit";
    public static final String USER_DEL       = "platform:user:del";
    private BasePermission() {}
}
