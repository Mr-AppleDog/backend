package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.auth.converter.SysUserConverter;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.SysUserRoleMapper;
import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.criteria.SysUserRoleCriteria;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.SysUserRole;
import com.kunlun.auth.service.AccountUniquenessChecker;
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.auth.service.SysUserService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 平台用户服务实现 — 操作 sys_user / sys_user_role 平台表
 *
 * ⚠️ 同构 TenantUserServiceImpl 的用户管理方法，改：
 *   - Mapper/Entity 指向平台表（SysUserMapper/SysUser/SysUserRoleMapper/SysUserRole）
 *   - 角色相关复用 SysRoleService（getUserRoles 取角色ID，操作 sys_role/sys_user_role）
 *   - 无 tenantId（sys_user 无此列，不 set）
 *
 * ⚠️ assignRoles 直连 SysUserRoleMapper（先删后建，照 SysRoleServiceImpl.assignMenus 循环 insert 风格，
 *   不建 SysUserRoleService，B 简化）
 */
@Service
@RequiredArgsConstructor
public class SysUserServiceImpl extends BaseServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleService sysRoleService;
    private final PasswordEncoder passwordEncoder;
    private final AccountUniquenessChecker accountUniquenessChecker;   // hotfix08：account 全局查重

    @Override
    public BaseConverter<?, SysUser> getConverter() {
        return SysUserConverter.INSTANCE;
    }

    @Override
    public PageResult<SysUser> listUsers(SysUserCriteria criteria, int pageNum, int pageSize) {
        IPage<SysUser> page = new Page<>(pageNum, pageSize);
        IPage<SysUser> result = page(page, QueryBuilder.build(criteria));
        return PageResult.of(result.getRecords(), result.getTotal(), pageNum, pageSize);
    }

    @Override
    public Long createUser(RegisterDTO dto) {
        // account 至少一个（phone/email）— Service 层校验（注解难表达"至少一个"）
        BizAssert.isTrue(StrUtil.isNotBlank(dto.getPhone()) || StrUtil.isNotBlank(dto.getEmail()),
                AuthErrorCode.ACCOUNT_REQUIRED);

        // account 全局查重（跨 sys_user+tenant_user 两表）
        String account = StrUtil.isNotBlank(dto.getPhone()) ? dto.getPhone() : dto.getEmail();
        BizAssert.isFalse(accountUniquenessChecker.exists(account), AuthErrorCode.ACCOUNT_EXISTS);

        // username 不再查重（可重复显示名）

        // Converter 同名字段拷贝，password 加密 + status 默认值由 Service 补（规则7）
        SysUser user = SysUserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(0);
        // sys_user 无 tenantId（平台域），不 set
        save(user);
        return user.getId();
    }

    @Override
    public void updateUser(Long id, UserUpdateDTO dto) {
        SysUser user = getById(id);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        // Converter 非空字段覆盖（规则7）→ status/phone/email/realName 非 null 才覆盖
        SysUserConverter.INSTANCE.partialUpdate(dto, user);
        updateById(user);
    }

    @Override
    public List<Long> getRoleIds(Long userId) {
        // 复用 SysRoleService.getUserRoles（查 sys_user_role → sys_role）→ 取 roleId
        return sysRoleService.getUserRoles(userId).stream()
                .map(SysRole::getId)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(Long userId, List<Long> roleIds) {
        BizAssert.notNull(getById(userId), AuthErrorCode.USER_NOT_FOUND);

        // 全量覆盖：先删该用户的所有旧角色关联（sys_user_role），再按 roleIds 批量建新关联
        SysUserRoleCriteria delCriteria = new SysUserRoleCriteria();
        delCriteria.setUserId(userId);
        sysUserRoleMapper.delete(QueryBuilder.build(delCriteria));

        if (CollUtil.isNotEmpty(roleIds)) {
            roleIds.forEach(roleId -> {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                sysUserRoleMapper.insert(ur);
            });
        }
    }

    @Override
    public void resetPassword(Long userId, String newPassword) {
        SysUser user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
        user.setPassword(passwordEncoder.encode(newPassword));
        updateById(user);
    }
}
