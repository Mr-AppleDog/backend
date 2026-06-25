package com.kunlun.auth.service.impl;

import com.kunlun.auth.converter.TenantUserRoleConverter;
import com.kunlun.auth.mapper.TenantUserRoleMapper;
import com.kunlun.auth.model.entity.TenantUserRole;
import com.kunlun.auth.service.TenantUserRoleService;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 租户用户-角色关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class TenantUserRoleServiceImpl extends BaseServiceImpl<TenantUserRoleMapper, TenantUserRole> implements TenantUserRoleService {

    /** 关联表无独立 DTO，D=E=TenantUserRole；关联表无 update 场景，此 Converter 仅为满足基类 getConverter 契约 */
    @Override
    public BaseConverter<?, TenantUserRole> getConverter() {
        return TenantUserRoleConverter.INSTANCE;
    }
}
