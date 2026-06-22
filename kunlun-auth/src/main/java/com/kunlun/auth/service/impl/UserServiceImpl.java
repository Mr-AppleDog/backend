package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 用户服务实现 — 增强 getUserInfo
 *
 * ⚠️ 注入 RoleService 和 MenuService → 查角色和权限
 *   → 不直接注入 UserRoleService / RoleMenuService → 通过 RoleService / MenuService 聚合
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends BaseServiceImpl<UserMapper, User> implements UserService {

    private final JwtUtil jwtUtil;
    private final RoleService roleService;
    private final MenuService menuService;

    @Override
    public Long register(RegisterDTO dto) {
        long count = lambdaQuery()
                .eq(User::getUsername, dto.getUsername())
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.USERNAME_EXISTS);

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
        User user = lambdaQuery()
                .eq(User::getUsername, dto.getUsername())
                .one();
        BizAssert.notNull(user, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        boolean ok = BCrypt.checkpw(dto.getPassword(), user.getPassword());
        BizAssert.isTrue(ok, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        BizAssert.isTrue(user.getStatus() == 0, AuthErrorCode.ACCOUNT_DISABLED);

        String token = jwtUtil.generateToken(user.getId(), user.getRealName(), user.getTenantId());

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(user.getId());
        vo.setUserName(user.getRealName());
        vo.setTenantId(user.getTenantId());
        return vo;
    }

    @Override
    public PageResult<User> listUsers(UserCriteria criteria, int pageNum, int pageSize) {
        QueryWrapper<User> wrapper = QueryBuilder.build(criteria);
        wrapper.orderByDesc("create_time");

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
