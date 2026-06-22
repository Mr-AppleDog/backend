package com.kunlun.auth.service.impl;

import com.kunlun.auth.mapper.RoleMenuMapper;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 角色-菜单关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class RoleMenuServiceImpl extends BaseServiceImpl<RoleMenuMapper, RoleMenu> implements RoleMenuService {
}
