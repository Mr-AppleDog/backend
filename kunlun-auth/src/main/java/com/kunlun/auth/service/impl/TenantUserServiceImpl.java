package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.auth.constant.AuthConstant;
import com.kunlun.auth.converter.TenantUserConverter;
import com.kunlun.auth.converter.SysUserConverter;
import com.kunlun.auth.exception.AuthException;
import com.kunlun.auth.model.criteria.TenantUserCriteria;
import com.kunlun.auth.model.criteria.TenantUserRoleCriteria;
import com.kunlun.auth.model.dto.PlatformLoginDTO;
import com.kunlun.auth.model.dto.TenantLoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.TenantUser;
import com.kunlun.auth.model.entity.TenantUserRole;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.TenantUserMapper;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.auth.service.AccountUniquenessChecker;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.TenantRoleService;
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.auth.service.TenantUserRoleService;
import com.kunlun.auth.service.TenantUserService;
import com.kunlun.common.cache.util.RedisUtil;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;
import com.kunlun.common.security.context.SecurityUtils;
import com.kunlun.common.security.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 租户用户服务实现 — Spring Security 迁移后：login 走 AuthenticationManager
 *
 * ⚠️ 改造点（Spring Security 迁移）：
 *   register: BCrypt.hashpw(hutool) → passwordEncoder.encode(BCryptPasswordEncoder)
 *   login: 手写 BCrypt.checkpw → authenticationManager.authenticate
 *   防暴力破解 Redis 计数保留
 */
@Service
@RequiredArgsConstructor
public class TenantUserServiceImpl extends BaseServiceImpl<TenantUserMapper, TenantUser> implements TenantUserService {

    private final JwtUtil jwtUtil;
    private final RedisUtil redisUtil;
    private final TenantRoleService tenantRoleService;
    private final MenuService menuService;
    private final TenantUserRoleService tenantUserRoleService;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final SysUserMapper sysUserMapper;     // A-2 新增：平台用户查询
    private final SysRoleService sysRoleService;   // B 新增：平台角色/权限（getUserInfo 平台分支用）
    private final AccountUniquenessChecker accountUniquenessChecker;   // hotfix08：account 全局查重

    @Override
    public BaseConverter<?, TenantUser> getConverter() {
        return TenantUserConverter.INSTANCE;
    }

    @Override
    public Long register(RegisterDTO dto) {
        // account 至少一个（phone/email）— Service 层校验（注解难表达"至少一个"）
        BizAssert.isTrue(StrUtil.isNotBlank(dto.getPhone()) || StrUtil.isNotBlank(dto.getEmail()),
                AuthErrorCode.ACCOUNT_REQUIRED);

        // account 全局查重（跨 sys_user+tenant_user 两表）
        String account = StrUtil.isNotBlank(dto.getPhone()) ? dto.getPhone() : dto.getEmail();
        BizAssert.isFalse(accountUniquenessChecker.exists(account), AuthErrorCode.ACCOUNT_EXISTS);

        // username 不再查重（可重复显示名）

        // Converter 同名字段拷贝，password 加密 + status + tenantId 由 Service 补（规则7）
        TenantUser user = TenantUserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));   // BCryptPasswordEncoder 加密
        user.setStatus(0);
        user.setTenantId(SecurityUtils.getTenantId());   // ⚠️ 修既有 bug：register 未 set tenantId（登录后建用户才有值；公开 /v1/auth/register 无上下文为 null）
        save(user);
        return user.getId();
    }

    @Override
    public LoginVO login(TenantLoginDTO dto) {
        // 拼 principal：tenant::{account} → loadUserByUsername 解析路由（hotfix08：account 全局唯一，去 tenantCode）
        String principal = "tenant::" + dto.getAccount();
        return doLogin(principal, dto.getPassword());
    }

    @Override
    public LoginVO loginPlatform(PlatformLoginDTO dto) {
        // 拼 principal：platform::{account}（hotfix08：username → account）
        String principal = "platform::" + dto.getAccount();
        return doLogin(principal, dto.getPassword());
    }

    /**
     * 公共登录流程：防暴力破解 → authenticate → 签 token → LoginVO
     *
     * ⚠️ failKey 用 principal（带 realm+account）→ 跨账号不串台
     * ⚠️ 认证失败统一抛 USERNAME_OR_PASSWORD_WRONG（不区分用户不存在/密码错，防信息泄露）
     */
    private LoginVO doLogin(String principal, String password) {
        // ===== 1. 防暴力破解：检查是否被锁定 =====
        String failKey = AuthConstant.LOGIN_FAIL_KEY_PREFIX + principal;
        Object failCountObj = redisUtil.getWithTenant(failKey);
        long failCount = ObjectUtil.isNull(failCountObj) ? 0 : Long.parseLong(failCountObj.toString());
        BizAssert.isTrue(failCount < AuthConstant.LOGIN_FAIL_MAX_COUNT, AuthErrorCode.ACCOUNT_LOCKED);

        // ===== 2. Spring Security 认证（principal 带 realm 前缀，loadUserByUsername 解析路由）=====
        try {
            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(principal, password);
            Authentication authentication = authenticationManager.authenticate(authToken);

            // 认证成功 → principal 是 LoginUser
            LoginUser loginUser = (LoginUser) authentication.getPrincipal();

            // 登录成功 → 清零失败计数
            redisUtil.deleteWithTenant(failKey);

            // ===== 3. 签发 JWT（token 携带 realm/userType/permissions，请求级 @perm.has 直接生效）=====
            String token = jwtUtil.generateToken(loginUser.getRealm(), loginUser.getUserId(),
                    loginUser.getRealName(), loginUser.getTenantId(),
                    loginUser.getUserType(), loginUser.getPermissions());
            return buildLoginVO(token, loginUser);
        } catch (AuthenticationException e) {
            // 认证失败（租户不存在/用户不存在/密码错）→ 记录失败 + 抛
            recordLoginFail(failKey);
            throw new AuthException(AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);
        }
    }

    /** LoginVO 构造（从 LoginUser，login/loginPlatform 共用） */
    private LoginVO buildLoginVO(String token, LoginUser loginUser) {
        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(loginUser.getUserId());
        vo.setUserName(loginUser.getRealName());
        vo.setTenantId(loginUser.getTenantId());
        vo.setRealm(loginUser.getRealm());
        return vo;
    }

    /**
     * 记录登录失败 → 递增 Redis 计数器 + 刷新锁定时长
     *
     * ⚠️ increment 接受完整 Redis key（非 WithTenant 版）→ 用 buildTenantKey 手动拼前缀
     * ⚠️ 登录时无 SecurityContext → buildTenantKey 返回 global 段（kunlun:global:login:fail:xxx）
     */
    private void recordLoginFail(String failKey) {
        String fullKey = redisUtil.buildTenantKey(failKey);
        redisUtil.increment(fullKey, 1);
        redisUtil.expire(fullKey, AuthConstant.LOGIN_LOCK_SECONDS);
    }

    @Override
    public PageResult<TenantUser> listUsers(TenantUserCriteria criteria, int pageNum, int pageSize) {
        QueryWrapper<TenantUser> wrapper = QueryBuilder.build(criteria);

        IPage<TenantUser> page = new Page<>(pageNum, pageSize);
        IPage<TenantUser> result = page(page, wrapper);

        return PageResult.of(result.getRecords(), result.getTotal(), pageNum, pageSize);
    }

    @Override
    public UserInfoVO getUserInfo(Long userId) {
        Realm realm = SecurityUtils.getLoginUser().getRealm();

        // 平台用户 → 查 sys_user（SysUser）+ 平台角色/权限（SysRoleService 查 sys_role/sys_role_menu）
        if (realm == Realm.PLATFORM) {
            SysUser user = sysUserMapper.selectById(userId);
            BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
            List<SysRole> roles = sysRoleService.getUserRoles(userId);
            List<String> permissions = CollUtil.isNotEmpty(roles)
                    ? sysRoleService.getPermissionCodesByRoleIds(roles.stream().map(SysRole::getId).toList())
                    : List.of();
            UserInfoVO vo = SysUserConverter.INSTANCE.toUserInfoVO(user);
            vo.setRoles(roles.stream().map(SysRole::getRoleCode).toList());
            vo.setPermissions(permissions);
            return vo;
        }

        // 租户用户 → 现状逻辑（查 tenant_user）
        TenantUser user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        List<TenantRole> roles = tenantRoleService.getUserRoles(userId);
        List<String> permissions;
        if (CollUtil.isNotEmpty(roles)) {
            List<Long> roleIds = roles.stream().map(TenantRole::getId).toList();
            permissions = menuService.getPermissionCodesByRoleIds(roleIds);
        } else {
            permissions = List.of();
        }

        UserInfoVO vo = TenantUserConverter.INSTANCE.toUserInfoVO(user);
        vo.setRoles(roles.stream().map(TenantRole::getRoleCode).toList());
        vo.setPermissions(permissions);
        return vo;
    }

    @Override
    public void updateUser(Long id, UserUpdateDTO dto) {
        TenantUser user = getById(id);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        // Converter 非空字段覆盖（规则7）→ status/phone/email/realName 非 null 才覆盖
        TenantUserConverter.INSTANCE.partialUpdate(dto, user);
        updateById(user);
    }

    @Override
    public void assignRoles(Long userId, List<Long> roleIds) {
        BizAssert.notNull(getById(userId), AuthErrorCode.USER_NOT_FOUND);

        // 全量覆盖：先删该用户的所有旧角色关联，再按 roleIds 批量建新关联
        TenantUserRoleCriteria delCriteria = new TenantUserRoleCriteria();
        delCriteria.setUserId(userId);
        tenantUserRoleService.remove(QueryBuilder.build(delCriteria));

        if (CollUtil.isNotEmpty(roleIds)) {
            List<TenantUserRole> list = roleIds.stream().map(roleId -> {
                TenantUserRole ur = new TenantUserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                return ur;
            }).toList();
            tenantUserRoleService.saveBatch(list);
        }
    }

    @Override
    public void resetPassword(Long userId, String newPassword) {
        TenantUser user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
        user.setPassword(passwordEncoder.encode(newPassword));
        updateById(user);
    }
}
