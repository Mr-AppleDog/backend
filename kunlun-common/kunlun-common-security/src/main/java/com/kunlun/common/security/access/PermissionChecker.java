package com.kunlun.common.security.access;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;
import com.kunlun.common.security.context.SecurityUtils;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 权限校验器 — 接口级 @PreAuthorize("@perm.has('xxx')") 的统一入口
 *
 * ⚠️ 取代设计文档 §4 的 PermissionEvaluator 方案：
 *   §4 推荐 PermissionEvaluator（走 hasPermission）、§5 却用 hasAuthority（走 getAuthorities），
 *   两者入口不同、自相矛盾，super_admin 无法用前者通配后者。
 *   → 统一用一个 @Component("perm") Bean，逻辑集中、超管通配清晰。
 *
 * 校验规则：
 *   1. 无登录上下文 → false（@PreAuthorize 不通过 → 由 SecurityConfig accessDeniedHandler 兜底 403/401）
 *   2. 平台超管（realm=PLATFORM + userType=super_admin）→ 通配放行 true（Admin 拥有全部权限，不依赖具体码）
 *   3. 其余 → LoginUser.permissions 含该权限码才放行
 *
 * permissions 来源：token 带 permissions（登录时写入，filter 解析即得，见 JwtUtil）
 *   → 请求级 LoginUser.permissions 非空，本 Bean 直接 contains 命中，无需每请求查库
 *
 * 用法（Controller）：
 *   @PreAuthorize("@perm.has('tenant:user:list')")
 *   @PreAuthorize("@perm.has('platform:tenant:create')")
 *   @PreAuthorize("isAuthenticated()")   // 仅登录不限类型，不走本 Bean
 */
@Component("perm")
public class PermissionChecker {

    /**
     * 校验当前登录用户是否拥有指定权限码
     *
     * @param code 权限码（realm:resource:action，如 tenant:user:add）
     * @return 超管通配 true；其余按 permissions 命中；无上下文 false
     */
    public boolean has(String code) {
        LoginUser u = SecurityUtils.getLoginUser();
        if (ObjectUtil.isNull(u)) {
            return false;
        }
        // 平台超管通配放行（不依赖具体权限码，Admin 拥有全部权限）
        if (u.getRealm() == Realm.PLATFORM && "super_admin".equals(u.getUserType())) {
            return true;
        }
        // 其余按授予的权限码命中
        List<String> permissions = u.getPermissions();
        return CollUtil.isNotEmpty(permissions) && permissions.contains(code);
    }

    /**
     * 校验当前登录用户是否拥有任一权限码（双准入：平台 OR 租户）
     *
     * 用法：@PreAuthorize("@perm.hasAny('platform:tenant:list', 'tenant:tenant:list')")
     * 超管通配 true；其余按 permissions 命中任一即放行；无上下文 false
     *
     * @param codes 权限码可变参（任一命中即放行）
     */
    public boolean hasAny(String... codes) {
        LoginUser u = SecurityUtils.getLoginUser();
        if (ObjectUtil.isNull(u)) {
            return false;
        }
        // 平台超管通配放行（与 has 一致）
        if (u.getRealm() == Realm.PLATFORM && "super_admin".equals(u.getUserType())) {
            return true;
        }
        // 其余按授予的权限码命中任一
        List<String> permissions = u.getPermissions();
        if (CollUtil.isEmpty(permissions)) {
            return false;
        }
        return Arrays.stream(codes).anyMatch(permissions::contains);
    }
}
