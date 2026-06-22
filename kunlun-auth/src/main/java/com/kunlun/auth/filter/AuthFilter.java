package com.kunlun.auth.filter;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.exception.AuthException;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.MenuService;
import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.SecurityContext;
import com.kunlun.common.security.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 认证过滤器 — 增强：Token解析 + 权限检查
 *
 * 步骤14版：解析 Token → SecurityContext（不检查权限）
 * 步骤16版：解析 Token → SecurityContext → 查用户权限 → 检查接口权限
 *
 * ⚠️ 权限检查策略（简单版）：
 *   1. 白名单 → 放行（不解析 Token）
 *   2. 有 Token → 解析 → SecurityContext → 查用户权限列表 → 缓存到请求属性
 *   3. 非 API 接口（如静态资源）→ 放行
 *   4. API 接口 → 检查用户是否拥有对应权限标识
 *      → 有 → 放行
 *      → 没有 → 抛 PERMISSION_DENIED(1043)
 *
 * ⚠️ 渐进式设计：
 *   当前权限检查是"简单版" → 能覆盖基本场景
 *   → 不追求完美 → 先跑起来 → 后续迭代优化
 */
@Component
@RequiredArgsConstructor
public class AuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final RoleService roleService;
    private final MenuService menuService;

    /**
     * 白名单 — 不需要 Token 就能访问的路径
     */
    private static final List<String> WHITE_LIST = List.of(
            "/auth/login",
            "/auth/register",
            "/doc.html",
            "/swagger-ui",
            "/v3/api-docs",
            "/webjars",
            "/favicon.ico"
    );

    /**
     * 权限检查豁免路径 — 需要 Token 但不需要检查权限
     *   如：获取用户信息 → 任何登录用户都能查自己的信息 → 不需要权限标识
     */
    private static final List<String> PERMISSION_SKIP_LIST = List.of(
            "/user/info",
            "/user/list",
            "/role/list",
            "/menu/list",
            "/menu/tree"
    );

    /** 请求属性键名 — 权限标识列表缓存到请求属性 */
    private static final String ATTR_PERMISSIONS = "userPermissions";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();

        try {
            // 1. 白名单 → 直接放行
            if (isWhitelisted(uri)) {
                filterChain.doFilter(request, response);
                return;
            }

            // 2. 解析 Token → 设置 SecurityContext
            String authHeader = request.getHeader(SecurityConstant.HEADER_AUTHORIZATION);
            if (StrUtil.isNotBlank(authHeader) && authHeader.startsWith(SecurityConstant.TOKEN_PREFIX)) {
                String token = authHeader.substring(SecurityConstant.TOKEN_PREFIX_LENGTH);
                jwtUtil.setContextFromToken(token);

                // 3. 查用户权限 → 缓存到请求属性
                Long userId = SecurityContext.getUserId();
                if (userId != null) {
                    List<String> permissions = loadUserPermissions(userId);
                    request.setAttribute(ATTR_PERMISSIONS, permissions);
                }
            }

            // 4. 权限检查 → 非豁免路径需要检查
            if (!isPermissionSkipped(uri) && SecurityContext.getUserId() != null) {
                checkPermission(uri, request);
            }

            filterChain.doFilter(request, response);
        } finally {
            SecurityContext.clear();
        }
    }

    /**
     * 加载用户权限标识列表
     */
    private List<String> loadUserPermissions(Long userId) {
        List<Role> roles = roleService.getUserRoles(userId);
        if (CollUtil.isEmpty(roles)) {
            return List.of();
        }
        List<Long> roleIds = roles.stream()
                .map(Role::getId)
                .toList();
        return menuService.getPermissionCodesByRoleIds(roleIds);
    }

    /**
     * 权限检查 — 比对用户权限和接口所需权限
     */
    private void checkPermission(String uri, HttpServletRequest request) {
        List<String> permissions = (List<String>) request.getAttribute(ATTR_PERMISSIONS);

        // ADMIN 角色 → 超级权限 → 拥有所有权限 → 放行
        List<Role> roles = roleService.getUserRoles(SecurityContext.getUserId());
        boolean isAdmin = roles.stream()
                .anyMatch(role -> StrUtil.equals(role.getRoleCode(), "ADMIN"));
        if (isAdmin) {
            return;
        }

        // 从 URI 推导权限标识
        String requiredPermission = derivePermissionFromUri(uri);

        if (StrUtil.isBlank(requiredPermission)) {
            return;
        }

        if (CollUtil.isEmpty(permissions) || !permissions.contains(requiredPermission)) {
            throw new AuthException(AuthErrorCode.PERMISSION_DENIED);
        }
    }

    /**
     * 从 URI 推导权限标识
     *   /role/assignMenus → sys:role:assignMenus
     *   /menu/tree → sys:menu:tree
     */
    private String derivePermissionFromUri(String uri) {
        String path = StrUtil.removePrefix(uri, "/");
        if (StrUtil.isBlank(path)) {
            return "";
        }

        String[] segments = path.split("/");
        if (segments.length < 2) {
            return "";
        }

        return "sys:" + segments[0] + ":" + segments[1];
    }

    private boolean isWhitelisted(String uri) {
        for (String prefix : WHITE_LIST) {
            if (uri.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPermissionSkipped(String uri) {
        for (String skip : PERMISSION_SKIP_LIST) {
            if (uri.equals(skip)) {
                return true;
            }
        }
        return false;
    }
}
