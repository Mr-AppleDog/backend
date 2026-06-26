package com.kunlun.auth.service;


import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.TenantUserMapper;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.TenantUser;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

import cn.hutool.core.lang.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * account 全局唯一检查器 — 跨 sys_user + tenant_user 两表查 account 是否已存在
 *
 * ⚠️ account = 邮箱或手机号，跨两表全局唯一（一个 account 全网一个账号，不跨租户多账号）
 *    DB 单表 UNIQUE 只保证表内唯一；跨表唯一靠本检查器查两表
 *    （并发兜底靠 DB 单表 UNIQUE 抛 DuplicateKeyException，跨表并发窗口见 hotfix08 §14 风险2，校园场景可接受）
 *
 * ⚠️ 只依赖 Mapper（不依赖 Service），避免循环依赖
 *    register/createUser 调 exists(account) 做查重
 *
 * ⚠️ account 格式判断用 Hutool Validator（规则4 工具类）：
 *    isMobile → 查 phone 字段；否则查 email 字段（调用方 RegisterDTO 已校验 phone/email 格式）
 *
 * ⚠️ 规则6 豁免：本工具跨两表查 account，无对应单一 Entity 的 Criteria，用裸 QueryWrapper.eq
 *    这是规则6 的合法例外（跨表无 Criteria 可绑），业务层 Service/Controller 仍走 QueryBuilder+Criteria
 */
@Component
@RequiredArgsConstructor
public class AccountUniquenessChecker {

    private final SysUserMapper sysUserMapper;
    private final TenantUserMapper tenantUserMapper;

    /**
     * account 是否已存在（跨两表）
     *
     * @param account 手机号或邮箱
     * @return true=已存在（不可注册）
     */
    public boolean exists(String account) {
        // 按 account 格式选查询字段
        QueryWrapper<SysUser> sysWrapper = new QueryWrapper<>();
        QueryWrapper<TenantUser> tenantWrapper = new QueryWrapper<>();
        if (Validator.isMobile(account)) {
            sysWrapper.eq("phone", account);
            tenantWrapper.eq("phone", account);
        } else {
            // 调用方保证 account 是邮箱（RegisterDTO/登录已校验格式）
            sysWrapper.eq("email", account);
            tenantWrapper.eq("email", account);
        }
        // 两表各查一条（count > 0 即已存在）
        return sysUserMapper.selectCount(sysWrapper) > 0
                || tenantUserMapper.selectCount(tenantWrapper) > 0;
    }
}
