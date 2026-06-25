package com.kunlun.auth.service;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.TenantUserMapper;
import com.kunlun.auth.mapper.TenantLookupMapper;
import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.criteria.TenantUserCriteria;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.TenantUser;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Spring Security 用户加载 — 登录认证时由 AuthenticationManager 调用
 *
 * ⚠️ D 改造：登录分流（principal 拼 realm 前缀路由）
 *   TenantUserServiceImpl.doLogin 拼 principal = "realm::[tenantCode::]username"
 *   → loadUserByUsername 解析前缀 → loadPlatform（查 sys_user）/ loadTenant（tenantCode→tenantId→精确查 tenant_user）
 *   → A-2 的"先查 sys_user 后查 tenant_user"最小分流废弃（解决跨租户重名 + 平台/租户重名歧义）
 *
 * ⚠️ 平台用户 tenantId=null（sys_user 无 tenant_id 列）→ LoginUser.tenantId=null
 *   → TenantLineHandlerImpl 走 null 放行分支 → 平台用户可跨租户查数据（§1.3）
 *
 * ⚠️ B 改造：角色加载按 realm 分流
 *   平台 → SysRoleService（查 sys_role/sys_user_role/sys_role_menu + sys_menu，admin 平台角色在此）
 *   租户 → TenantRoleService（查 tenant_role/tenant_user_role/tenant_role_menu + sys_menu）
 *   认证阶段无 SecurityContext → 租户拦截器放行 → 平台/租户表都能按 username/userId 查到
 *
 * ⚠️ 断环（hotfix01）：直连 Mapper 查询，不依赖 UserService（避免构造器循环依赖）
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final TenantUserMapper tenantUserMapper;           // 租户用户（tenant_user）
    private final SysUserMapper sysUserMapper;     // 平台用户（sys_user，A-2 新增）
    private final TenantLookupMapper tenantLookupMapper;   // D 新增：按 tenantCode 查租户ID（登录用）
    private final TenantRoleService tenantRoleService;
    private final MenuService menuService;
    private final SysRoleService sysRoleService;   // B 新增：平台角色（平台分支用）

    @Override
    public UserDetails loadUserByUsername(String principal) throws UsernameNotFoundException {
        // principal 格式：platform::{username} 或 tenant::{tenantCode}::{username}
        // 由 TenantUserServiceImpl.doLogin 拼接（username 拼域前缀，复用默认 DaoAuthenticationProvider）
        String[] parts = principal.split("::", 3);
        if (parts.length < 2) {
            throw new UsernameNotFoundException("无效的登录凭证格式");
        }
        Realm realm;
        try {
            realm = Realm.valueOf(parts[0].toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new UsernameNotFoundException("无效的登录凭证格式");
        }

        return switch (realm) {
            case PLATFORM -> loadPlatform(parts[1]);                       // username
            case TENANT   -> loadTenant(parts[1], parts[2]);               // tenantCode, username
            case USER     -> throw new UsernameNotFoundException("C端登录未开放（Phase 7）");
        };
    }

    /**
     * 平台登录：查 sys_user（SysUserCriteria.username 是 EQ 精确匹配；sys_user 在 IGNORE_TENANT_TABLES）
     * 平台 tenantId=null（sys_user 无 tenant_id 列）→ LoginUser.tenantId=null → 拦截器放行跨租户查
     */
    private LoginUser loadPlatform(String username) {
        SysUserCriteria c = new SysUserCriteria();
        c.setUsernameExact(username);
        SysUser u = sysUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.PLATFORM, null);
    }

    /**
     * 租户登录：tenantCode → tenantId → 精确查 tenant_user(tenantId, username)
     *
     * ⚠️ 方案 Y（criteria 加内部字段）：criteria 自拼 WHERE tenant_id=? AND username=?
     *   认证阶段 SecurityUtils.getTenantId()=null → 拦截器 ignoreTable 放行（不拼 tenant_id）
     *   → 由 criteria 的 tenantId + usernameExact 自拼，精确查 (tenantId, username)
     *   不依赖拦截器、无 ThreadLocal、无时序约束
     */
    private LoginUser loadTenant(String tenantCode, String username) {
        Long tenantId = tenantLookupMapper.selectIdByCode(tenantCode);
        if (tenantId == null) {
            throw new UsernameNotFoundException("租户不存在");
        }

        TenantUserCriteria c = new TenantUserCriteria();
        c.setTenantId(tenantId);
        c.setUsernameExact(username);
        TenantUser u = tenantUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.TENANT, tenantId);
    }

    /**
     * 构造 LoginUser — 平台/租户共用，仅 realm + tenantId + 字段来源不同
     *
     * @param userId      平台取 sysUser.getId()，租户取 user.getId()
     * @param realName    同上
     * @param password    同上（密文，供 BCryptPasswordEncoder 校验）
     * @param status      同上
     * @param realm       PLATFORM / TENANT
     * @param tenantId    平台传 null，租户传 user.getTenantId()
     */
    private LoginUser buildLoginUser(Long userId, String realName, String password,
                                     Integer status, Realm realm, Long tenantId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setRealm(realm);
        loginUser.setUserId(userId);
        loginUser.setRealName(realName);
        loginUser.setTenantId(tenantId);
        loginUser.setPassword(password);
        loginUser.setStatus(status);
        // 角色 + 权限加载：按 realm 分流（平台 SysRoleService / 租户 TenantRoleService+MenuService）
        loadRolesAndPermissions(loginUser, userId);
        return loginUser;
    }

    /** 平台用户 → LoginUser（tenantId=null） */
    private LoginUser buildLoginUser(SysUser u, Realm realm, Long tenantId) {
        return buildLoginUser(u.getId(), u.getRealName(), u.getPassword(),
                u.getStatus(), realm, tenantId);
    }

    /** 租户用户 → LoginUser */
    private LoginUser buildLoginUser(TenantUser u, Realm realm, Long tenantId) {
        return buildLoginUser(u.getId(), u.getRealName(), u.getPassword(),
                u.getStatus(), realm, tenantId);
    }

    /**
     * 加载角色 → userType + permissions（按 realm 分流）
     * 平台 → SysRoleService 查 sys_role/sys_user_role/sys_role_menu + sys_menu
     * 租户 → TenantRoleService 查 tenant_role/tenant_user_role/tenant_role_menu + sys_menu
     * 认证阶段无 SecurityContext → 拦截器放行 → 两域表都能查到
     */
    private void loadRolesAndPermissions(LoginUser loginUser, Long userId) {
        if (loginUser.getRealm() == Realm.PLATFORM) {
            // 平台 → SysRoleService（查 sys_role/sys_user_role/sys_role_menu + sys_menu）
            List<SysRole> roles = sysRoleService.getUserRoles(userId);
            loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
            if (CollUtil.isNotEmpty(roles)) {
                loginUser.setPermissions(sysRoleService.getPermissionCodesByRoleIds(
                        roles.stream().map(SysRole::getId).toList()));
            }
        } else {
            // 租户 → TenantRoleService（查 tenant_role/tenant_user_role/tenant_role_menu + sys_menu）
            List<TenantRole> roles = tenantRoleService.getUserRoles(userId);
            loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
            if (CollUtil.isNotEmpty(roles)) {
                loginUser.setPermissions(menuService.getPermissionCodesByRoleIds(
                        roles.stream().map(TenantRole::getId).toList()));
            }
        }
    }
}
