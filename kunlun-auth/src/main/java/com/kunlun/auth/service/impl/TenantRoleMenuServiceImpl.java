package com.kunlun.auth.service.impl;

import com.kunlun.auth.converter.TenantRoleMenuConverter;
import com.kunlun.auth.mapper.TenantRoleMenuMapper;
import com.kunlun.auth.model.entity.TenantRoleMenu;
import com.kunlun.auth.service.TenantRoleMenuService;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 租户角色-菜单关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class TenantRoleMenuServiceImpl extends BaseServiceImpl<TenantRoleMenuMapper, TenantRoleMenu> implements TenantRoleMenuService {

    /** 关联表无独立 DTO，D=E=TenantRoleMenu；关联表无 update 场景，此 Converter 仅为满足基类 getConverter 契约 */
    @Override
    public BaseConverter<?, TenantRoleMenu> getConverter() {
        return TenantRoleMenuConverter.INSTANCE;
    }
}
