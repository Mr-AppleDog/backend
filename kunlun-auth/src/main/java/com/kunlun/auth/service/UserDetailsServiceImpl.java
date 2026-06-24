package com.kunlun.auth.service;

import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.User;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.security.context.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Spring Security 用户加载 — 登录认证时由 AuthenticationManager 调用
 *
 * ⚠️ loadUserByUsername → 查 user + permissions → LoginUser(UserDetails)
 *   → BCryptPasswordEncoder 校验密码 → 认证成功 → principal=LoginUser
 * ⚠️ 用户不存在 → 抛 UsernameNotFoundException（Spring Security 标准）
 *   → AuthenticationManager 转 BadCredentialsException → login catch AuthenticationException
 *
 * ⚠️ 断环（hotfix01）：原注入 UserService 会与 UserServiceImpl→AuthenticationManager→本类 形成构造器循环依赖。
 *   本类职责就是"按用户名加载用户"，改为直连 UserMapper 查询，不再依赖 UserService，环断。
 *   selectOne(QueryBuilder.build(...)) 仍走规则6 单一入口。
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserMapper userMapper;
    private final RoleService roleService;
    private final MenuService menuService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 查用户（多租户登录简化：暂按 username 查，见方案 4.3）
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(username);
        User user = userMapper.selectOne(QueryBuilder.build(criteria));
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setRealName(user.getRealName());
        loginUser.setTenantId(user.getTenantId());
        loginUser.setPassword(user.getPassword());     // 密文，供 BCryptPasswordEncoder 校验
        loginUser.setStatus(user.getStatus());

        // 加载权限标识 → authorities（@PreAuthorize 用）
        List<Role> roles = roleService.getUserRoles(user.getId());
        if (!roles.isEmpty()) {
            List<Long> roleIds = roles.stream().map(Role::getId).toList();
            List<String> permissions = menuService.getPermissionCodesByRoleIds(roleIds);
            loginUser.setPermissions(permissions);
        }

        return loginUser;
    }
}
