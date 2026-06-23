package com.kunlun.common.security.context;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 安全工具 — 从 SecurityContextHolder 取当前登录用户（替换原自定义 SecurityContext）
 *
 * ⚠️ 方法签名与原 SecurityContext 完全一致（getUserId/getUserName/getTenantId）
 *   → 全项目引用点只需改 import（SecurityContext → SecurityUtils），调用不变
 *
 * ⚠️ 无登录场景（系统初始化/Feign 内部调用未带 token）→ getLoginUser 返回 null → 各 get 返回 null
 *   → 和原 SecurityContext 行为一致（无上下文返回 null）
 */
public class SecurityUtils {

    /** 取当前 LoginUser（无登录返回 null） */
    public static LoginUser getLoginUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        return principal instanceof LoginUser ? (LoginUser) principal : null;
    }

    public static Long getUserId() {
        LoginUser u = getLoginUser();
        return u == null ? null : u.getUserId();
    }

    public static String getUserName() {
        LoginUser u = getLoginUser();
        return u == null ? null : u.getRealName();
    }

    public static Long getTenantId() {
        LoginUser u = getLoginUser();
        return u == null ? null : u.getTenantId();
    }
}
