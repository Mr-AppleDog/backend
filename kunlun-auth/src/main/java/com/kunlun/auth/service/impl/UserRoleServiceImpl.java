package com.kunlun.auth.service.impl;

import com.kunlun.auth.converter.UserRoleConverter;
import com.kunlun.auth.mapper.UserRoleMapper;
import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.auth.service.UserRoleService;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 用户-角色关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class UserRoleServiceImpl extends BaseServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {

    /** 关联表无独立 DTO，D=E=UserRole；关联表无 update 场景，此 Converter 仅为满足基类 getConverter 契约 */
    @Override
    public BaseConverter<?, UserRole> getConverter() {
        return UserRoleConverter.INSTANCE;
    }
}
