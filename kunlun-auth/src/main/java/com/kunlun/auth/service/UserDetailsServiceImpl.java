package com.kunlun.auth.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.User;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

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

        // 三 realm 地基：平台账号 tenant_id 为 null（拆表前遗留）或 0（SUPER_TENANT_ID）→ PLATFORM；其余 → TENANT
        // ⚠️ null 也要判 PLATFORM：admin 历史数据 tenant_id=NULL（非 0），单判 ==0 会误判 TENANT → 超管通配失效
        loginUser.setRealm((ObjectUtil.isNull(user.getTenantId())
                || Objects.equals(user.getTenantId(), MybatisConstant.SUPER_TENANT_ID))
                ? Realm.PLATFORM : Realm.TENANT);

        // 加载角色 → 权限标识（@PreAuthorize 用）
        List<Role> roles = roleService.getUserRoles(user.getId());
        // userType = 主角色码（super_admin/tenant_admin 等，超管通配放行用）
        loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
        if (CollUtil.isNotEmpty(roles)) {
            List<Long> roleIds = roles.stream().map(Role::getId).toList();
            List<String> permissions = menuService.getPermissionCodesByRoleIds(roleIds);
            loginUser.setPermissions(permissions);
        }

        return loginUser;
    }
}
