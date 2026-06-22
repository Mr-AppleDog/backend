package com.kunlun.auth.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.dto.LoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.service.UserService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 用户服务实现
 *
 * extends BaseServiceImpl<UserMapper, User> → 自动拥有 IService 全部 CRUD
 *   - lambdaQuery() / save() / getById() ... 都是父类的
 *
 * 注入 JwtUtil → 登录时签发 Token
 *
 * ⚠️ 密码用 BCrypt（Hutool 提供，cn.hutool.crypto.digest.BCrypt）
 *   hashpw(明文) → 存库（每次哈希结果不同，带随机盐）
 *   checkpw(明文, 哈希) → 校验
 *   → BCrypt 抗彩虹表、抗暴力破解，比 MD5 安全
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends BaseServiceImpl<UserMapper, User> implements UserService {

    private final JwtUtil jwtUtil;

    /**
     * 注册
     */
    @Override
    public Long register(RegisterDTO dto) {
        // 1. 检查用户名是否已存在（租户内唯一）
        long count = lambdaQuery()
                .eq(User::getUsername, dto.getUsername())
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.USERNAME_EXISTS);

        // 2. 组装用户，密码 BCrypt 加密
        User user = new User();
        user.setUsername(dto.getUsername());
        user.setPassword(BCrypt.hashpw(dto.getPassword()));   // 明文 → 哈希
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setStatus(0);                                       // 0=正常

        // 3. 保存（BaseEntity 的审计字段由 AutoFillMetaObjectHandler 自动填充）
        save(user);

        return user.getId();                                      // save 后 id 自动回填
    }

    /**
     * 登录
     */
    @Override
    public LoginVO login(LoginDTO dto) {
        // 1. 按用户名查用户
        User user = lambdaQuery()
                .eq(User::getUsername, dto.getUsername())
                .one();
        // 不暴露"用户不存在"，统一提示"用户名或密码错误"（防枚举攻击）
        BizAssert.notNull(user, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        // 2. 校验密码（BCrypt：明文 vs 库里的哈希）
        boolean ok = BCrypt.checkpw(dto.getPassword(), user.getPassword());
        BizAssert.isTrue(ok, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        // 3. 校验账号状态
        BizAssert.isTrue(user.getStatus() == 0, AuthErrorCode.ACCOUNT_DISABLED);

        // 4. 签发 Token（tenantId 暂用 null，将来多租户时从 user 取）
        String token = jwtUtil.generateToken(user.getId(), user.getRealName(), user.getTenantId());

        // 5. 组装返回
        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(user.getId());
        vo.setUserName(user.getRealName());
        vo.setTenantId(user.getTenantId());
        return vo;
    }

    /**
     * 用户列表查询 — QueryBuilder 一行代码生成 QueryWrapper
     */
    @Override
    public PageResult<User> listUsers(UserCriteria criteria, int pageNum, int pageSize) {
        // QueryBuilder 一行代码生成 QueryWrapper
        QueryWrapper<User> wrapper = QueryBuilder.build(criteria);
        // 默认按创建时间倒序
        wrapper.orderByDesc("create_time");

        // 分页查询
        IPage<User> page = new Page<>(pageNum, pageSize);
        IPage<User> result = page(page, wrapper);

        return PageResult.of(result.getRecords(), result.getTotal(), pageNum, pageSize);
    }
}
