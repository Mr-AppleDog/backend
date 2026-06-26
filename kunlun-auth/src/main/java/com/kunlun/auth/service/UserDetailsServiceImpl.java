package com.kunlun.auth.service;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.TenantUserMapper;
import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.criteria.TenantUserCriteria;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.TenantUser;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;

import cn.hutool.core.lang.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Spring Security 用户加载 — 登录认证时由 AuthenticationManager 调用
 *
 * ⚠️ hotfix08 改造：account 全局唯一登录模型
 *   TenantUserServiceImpl.doLogin 拼 principal = "realm::account"（两段）
 *   → loadUserByUsername 解析 realm + account → loadPlatform（按 account 查 sys_user）/ loadTenant（按 account 查 tenant_user 取 tenantId）
 *   → 不再需要 tenantCode 定位租户（account 跨 sys_user+tenant_user 全局唯一，命中即定租户）
 *   → 回退 D 阶段 tenantCode 分流：principal 三段→两段，废弃 TenantLookupMapper（不再注入）
 *
 * ⚠️ account 格式判断用 Hutool Validator（规则4 工具类）：isMobile(account) → 查 phone；否则查 email
 *
 * ⚠️ 平台用户 tenantId=null（sys_user 无 tenant_id 列）→ LoginUser.tenantId=null
 *   → TenantLineHandlerImpl 走 null 放行分支 → 平台用户可跨租户查数据
 *
 * ⚠️ B 改造：角色加载按 realm 分流
 *   平台 → SysRoleService（查 sys_role/sys_user_role/sys_role_menu + sys_menu，admin 平台角色在此）
 *   租户 → TenantRoleService（查 tenant_role/tenant_user_role/tenant_role_menu + sys_menu）
 *   认证阶段无 SecurityContext → 租户拦截器放行 → account 全局查 tenant_user 命中一条
 *
 * ⚠️ 断环（hotfix01）：直连 Mapper 查询，不依赖 UserService（避免构造器循环依赖）
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final TenantUserMapper tenantUserMapper;           // 租户用户（tenant_user）
    private final SysUserMapper sysUserMapper;                  // 平台用户（sys_user）
    private final TenantRoleService tenantRoleService;
    private final MenuService menuService;
    private final SysRoleService sysRoleService;                // 平台角色（平台分支用）

    @Override
    public UserDetails loadUserByUsername(String principal) throws UsernameNotFoundException {
        // principal 格式（hotfix08）：platform::{account} 或 tenant::{account}
        // 由 TenantUserServiceImpl.doLogin 拼接（account 拼域前缀，复用默认 DaoAuthenticationProvider）
        // （D 阶段三段 tenant::tenantCode::username 废弃 → split("::", 2) 限两段，account 本身不含 ::）
        String[] parts = principal.split("::", 2);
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
            case PLATFORM -> loadPlatform(parts[1]);      // account
            case TENANT   -> loadTenant(parts[1]);        // account
            case USER     -> throw new UsernameNotFoundException("C端登录未开放（Phase 7）");
        };
    }

    /**
     * 平台登录：按 account 查 sys_user（hotfix08：account=邮箱/手机号，全局唯一）
     * account 格式判断用 Hutool Validator → 查 phone 或 email
     * 平台 tenantId=null（sys_user 无 tenant_id 列）→ LoginUser.tenantId=null → 拦截器放行跨租户查
     */
    private LoginUser loadPlatform(String account) {
        SysUserCriteria c = new SysUserCriteria();
        if (Validator.isMobile(account)) {
            c.setPhone(account);
        } else {
            c.setEmail(account);
        }
        SysUser u = sysUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.PLATFORM, null);
    }

    /**
     * 租户登录：按 account 查 tenant_user（hotfix08：account 全局唯一，命中即定租户，取 tenantId）
     * 不再需要 tenantCode→tenantId（TenantLookupMapper 废弃）
     *
     * ⚠️ 认证阶段 SecurityUtils.getTenantId()=null → 拦截器放行（不拼 tenant_id）
     *    → 由 criteria 的 phone/email 自拼 WHERE，account 全局唯一命中一条（migration 后 uk_phone/uk_email 兜底）
     */
    private LoginUser loadTenant(String account) {
        TenantUserCriteria c = new TenantUserCriteria();
        if (Validator.isMobile(account)) {
            c.setPhone(account);
        } else {
            c.setEmail(account);
        }
        TenantUser u = tenantUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.TENANT, u.getTenantId());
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
