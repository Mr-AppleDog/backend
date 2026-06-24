package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.auth.constant.AuthConstant;
import com.kunlun.auth.converter.UserConverter;
import com.kunlun.auth.exception.AuthException;
import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.dto.LoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.UserService;
import com.kunlun.common.cache.util.RedisUtil;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.context.LoginUser;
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
 * 用户服务实现 — Spring Security 迁移后：login 走 AuthenticationManager
 *
 * ⚠️ 改造点（Spring Security 迁移）：
 *   register: BCrypt.hashpw(hutool) → passwordEncoder.encode(BCryptPasswordEncoder)
 *   login: 手写 BCrypt.checkpw → authenticationManager.authenticate
 *   防暴力破解 Redis 计数保留
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends BaseServiceImpl<UserMapper, User> implements UserService {

    private final JwtUtil jwtUtil;
    private final RedisUtil redisUtil;
    private final RoleService roleService;
    private final MenuService menuService;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;

    @Override
    public BaseConverter<?, User> getConverter() {
        return UserConverter.INSTANCE;
    }

    @Override
    public Long register(RegisterDTO dto) {
        // 检查用户名唯一性 → QueryBuilder + BizAssert.isNull
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(dto.getUsername());
        User existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.USERNAME_EXISTS);

        // Converter 同名字段拷贝，password 加密 + status 默认值由 Service 补（规则7）
        User user = UserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));   // BCryptPasswordEncoder 加密
        user.setStatus(0);

        save(user);
        return user.getId();
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        // ===== 1. 防暴力破解：检查是否被锁定 =====
        String failKey = AuthConstant.LOGIN_FAIL_KEY_PREFIX + dto.getUsername();
        Object failCountObj = redisUtil.getWithTenant(failKey);
        long failCount = ObjectUtil.isNull(failCountObj) ? 0 : Long.parseLong(failCountObj.toString());
        BizAssert.isTrue(failCount < AuthConstant.LOGIN_FAIL_MAX_COUNT, AuthErrorCode.ACCOUNT_LOCKED);

        // ===== 2. Spring Security 认证（替换手写 BCrypt.checkpw）=====
        try {
            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(dto.getUsername(), dto.getPassword());
            Authentication authentication = authenticationManager.authenticate(authToken);

            // 认证成功 → principal 是 LoginUser
            LoginUser loginUser = (LoginUser) authentication.getPrincipal();

            // 登录成功 → 清零失败计数
            redisUtil.deleteWithTenant(failKey);

            // ===== 3. 签发 JWT =====
            String token = jwtUtil.generateToken(loginUser.getUserId(), loginUser.getRealName(), loginUser.getTenantId());

            // 构造 LoginVO（从 loginUser 取，不重查 User）
            LoginVO vo = new LoginVO();
            vo.setToken(token);
            vo.setUserId(loginUser.getUserId());
            vo.setUserName(loginUser.getRealName());
            vo.setTenantId(loginUser.getTenantId());
            return vo;
        } catch (AuthenticationException e) {
            // 认证失败（用户不存在/密码错）→ 记录失败 + 抛
            recordLoginFail(failKey);
            throw new AuthException(AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);
        }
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
    public PageResult<User> listUsers(UserCriteria criteria, int pageNum, int pageSize) {
        QueryWrapper<User> wrapper = QueryBuilder.build(criteria);

        IPage<User> page = new Page<>(pageNum, pageSize);
        IPage<User> result = page(page, wrapper);

        return PageResult.of(result.getRecords(), result.getTotal(), pageNum, pageSize);
    }

    @Override
    public UserInfoVO getUserInfo(Long userId) {
        User user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        List<Role> roles = roleService.getUserRoles(userId);

        List<String> permissions;
        if (CollUtil.isNotEmpty(roles)) {
            List<Long> roleIds = roles.stream()
                    .map(Role::getId)
                    .toList();
            permissions = menuService.getPermissionCodesByRoleIds(roleIds);
        } else {
            permissions = List.of();
        }

        // Converter 完成字段不同名映射，roles/permissions 聚合字段由 Service 补（规则7）
        UserInfoVO vo = UserConverter.INSTANCE.toUserInfoVO(user);
        vo.setRoles(roles.stream()
                .map(Role::getRoleCode)
                .toList());
        vo.setPermissions(permissions);
        return vo;
    }
}
