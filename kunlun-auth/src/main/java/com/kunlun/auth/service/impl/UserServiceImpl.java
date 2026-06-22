package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.auth.constant.AuthConstant;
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
import com.kunlun.common.core.exception.BaseException;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 用户服务实现 — login() 加防暴力破解
 *
 * ⚠️ 注入变化：新增 RedisUtil → 用于登录失败计数
 *
 * ⚠️ login() 方法结构变化（步骤18）：
 *   原来 → BizAssert 连续断言 → 抛异常后无法做 Redis 操作
 *   现在 → if-else + throw → 先记录失败再抛异常 → 保证计数器准确
 *   → 其他方法（register/listUsers/getUserInfo）仍用 BizAssert → 不变
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends BaseServiceImpl<UserMapper, User> implements UserService {

    private final JwtUtil jwtUtil;
    private final RedisUtil redisUtil;
    private final RoleService roleService;
    private final MenuService menuService;

    @Override
    public Long register(RegisterDTO dto) {
        // 检查用户名唯一性 → QueryBuilder + BizAssert.isNull
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(dto.getUsername());
        User existing = getOne(QueryBuilder.build(criteria));
        BizAssert.isNull(existing, AuthErrorCode.USERNAME_EXISTS);

        User user = new User();
        user.setUsername(dto.getUsername());
        user.setPassword(BCrypt.hashpw(dto.getPassword()));
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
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

        // ===== 2. 查用户 → QueryBuilder =====
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(dto.getUsername());
        User user = getOne(QueryBuilder.build(criteria));

        // 用户不存在 → 记录失败 + 抛异常
        if (ObjectUtil.isNull(user)) {
            recordLoginFail(failKey);
            throw new BaseException(AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);
        }

        // ===== 3. 验密码 =====
        boolean passwordOk = BCrypt.checkpw(dto.getPassword(), user.getPassword());

        if (!passwordOk) {
            recordLoginFail(failKey);
            throw new BaseException(AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);
        }

        // ===== 4. 检账号状态 =====
        // 账号禁用不记录失败次数（禁用是管理员操作，不是攻击者导致的）
        BizAssert.isTrue(user.getStatus() == 0, AuthErrorCode.ACCOUNT_DISABLED);

        // ===== 5. 登录成功 → 清零失败计数 =====
        redisUtil.deleteWithTenant(failKey);

        // ===== 6. 签发 JWT =====
        String token = jwtUtil.generateToken(user.getId(), user.getRealName(), user.getTenantId());

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(user.getId());
        vo.setUserName(user.getRealName());
        vo.setTenantId(user.getTenantId());
        return vo;
    }

    /**
     * 记录登录失败 → 递增 Redis 计数器 + 设置/刷新锁定时长
     *
     * ⚠️ 为什么用 increment 而不是 set？
     *   increment 是原子操作 → 并发请求不会覆盖 → 安全
     *   set 需要先 get 再 set → 并发下可能丢失计数 → 不安全
     *
     * ⚠️ 为什么每次失败都刷新 TTL？
     *   锁定30分钟 → 意味着"最后一次失败后30分钟解锁"
     *   → 如果不刷新 → 第1次失败后30分钟 key 过期 → 但第2-5次可能发生在第29分钟
     *   → 刷新 TTL → 保证从最后一次失败开始算30分钟 → 更合理
     *
     * ⚠️ 为什么用 buildTenantKey 而不是直接拼 key？
     *   increment() 接受完整 Redis key → 不是 WithTenant 版本 → 需要手动拼租户前缀
     *   → buildTenantKey(failKey) = "kunlun:tenant:{tenantId}:login:fail:{username}"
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

        UserInfoVO vo = new UserInfoVO();
        vo.setUserId(user.getId());
        vo.setUserName(user.getRealName());
        vo.setTenantId(user.getTenantId());
        vo.setLoginName(user.getUsername());
        vo.setRoles(roles.stream()
                .map(Role::getRoleCode)
                .toList());
        vo.setPermissions(permissions);
        return vo;
    }
}
