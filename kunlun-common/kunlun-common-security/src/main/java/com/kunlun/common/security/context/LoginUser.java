package com.kunlun.common.security.context;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * 登录用户 — Spring Security 的 UserDetails 实现
 *
 * 替换原自定义 SecurityContext 的角色：
 *   原 SecurityContext 存 userId/userName/tenantId（ThreadLocal）
 *   → 现存入 SecurityContextHolder.authentication.principal = LoginUser
 *   → SecurityUtils 从 SecurityContextHolder 取 LoginUser
 *
 * ⚠️ authorities = 用户权限标识列表（sys:user:add 等）
 *   → @PreAuthorize("hasAuthority('sys:user:add')") 用
 */
@Data
public class LoginUser implements UserDetails {

    private Realm realm;          // 用户域（PLATFORM/TENANT/USER），决定走哪套身份表/权限池/数据范围
    private Long userId;
    private String realName;
    private Long tenantId;        // platform 域为 null（本阶段 Admin 仍为 0）

    @JsonIgnore
    private String password;        // 数据库密文（登录校验用，不序列化）

    private String userType;        // 主角色码（如 super_admin/tenant_admin），超管通配放行用

    private List<String> permissions;   // 原始权限标识（如 sys:user:add）
    private Integer status;             // 账号状态：0正常 1禁用

    @JsonIgnore
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (permissions == null) {
            return List.of();
        }
        return permissions.stream()
                .filter(StrUtil::isNotBlank)   // 过滤 null/空串（菜单 permission 可能为空，SimpleGrantedAuthority 拒绝空白）
                .map(SimpleGrantedAuthority::new)
                .toList();
    }

    @JsonIgnore
    @Override
    public String getPassword() { return password; }

    @Override
    public String getUsername() { return realName; }

    @JsonIgnore
    @Override
    public boolean isAccountNonExpired() { return true; }

    @JsonIgnore
    @Override
    public boolean isAccountNonLocked() { return true; }

    @JsonIgnore
    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @JsonIgnore
    @Override
    public boolean isEnabled() { return status == null || status == 0; }
}
