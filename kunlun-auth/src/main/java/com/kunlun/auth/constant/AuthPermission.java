package com.kunlun.auth.constant;

/**
 * 租户域权限码常量 — 管租户内用户/角色/菜单（tenant:*）
 *
 * ⚠️ 归 kunlun-auth（规则5：常量跟着模块走）— 供 auth 租户域接口引用
 *    现有 Controller 的 @perm.has('tenant:role:add') 等裸字符串 G 阶段统一替换为常量引用
 *    （SpEL：@perm.has(T(com.kunlun.auth.constant.AuthPermission).ROLE_ADD)）
 */
public final class AuthPermission {
    public static final String USER_LIST  = "tenant:user:list";
    public static final String USER_ADD   = "tenant:user:add";
    public static final String USER_EDIT  = "tenant:user:edit";
    public static final String USER_DEL   = "tenant:user:del";
    public static final String USER_READ  = "tenant:user:read";
    public static final String ROLE_LIST  = "tenant:role:list";
    public static final String ROLE_ADD   = "tenant:role:add";
    public static final String ROLE_EDIT  = "tenant:role:edit";
    public static final String ROLE_DEL   = "tenant:role:del";
    public static final String ROLE_READ  = "tenant:role:read";
    public static final String ROLE_PERM  = "tenant:role:perm";
    public static final String MENU_LIST  = "tenant:menu:list";
    public static final String MENU_ADD   = "tenant:menu:add";
    public static final String MENU_EDIT  = "tenant:menu:edit";
    public static final String MENU_DEL   = "tenant:menu:delete";
    // 租户自助套餐操作
    public static final String PLAN_SUBSCRIBE = "tenant:plan:subscribe";
    public static final String PLAN_CHANGE    = "tenant:plan:change";
    private AuthPermission() {}
}
