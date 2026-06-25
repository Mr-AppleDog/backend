package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.TenantRoleMenu;
import org.apache.ibatis.annotations.Mapper;

/** 租户角色-菜单关联 Mapper — extends BaseMapper<TenantRoleMenu> 自动拥有 CRUD */
@Mapper
public interface TenantRoleMenuMapper extends BaseMapper<TenantRoleMenu> {
}
