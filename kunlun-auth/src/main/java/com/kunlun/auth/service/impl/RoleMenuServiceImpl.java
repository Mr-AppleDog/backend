package com.kunlun.auth.service.impl;

import com.kunlun.auth.converter.RoleMenuConverter;
import com.kunlun.auth.mapper.RoleMenuMapper;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 角色-菜单关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class RoleMenuServiceImpl extends BaseServiceImpl<RoleMenuMapper, RoleMenu> implements RoleMenuService {

    /** 关联表无独立 DTO，D=E=RoleMenu；关联表无 update 场景，此 Converter 仅为满足基类 getConverter 契约 */
    @Override
    public BaseConverter<?, RoleMenu> getConverter() {
        return RoleMenuConverter.INSTANCE;
    }
}
