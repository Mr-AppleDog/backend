package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.RoleMenu;
import org.apache.ibatis.annotations.Mapper;

/** 角色-菜单关联 Mapper — extends BaseMapper<RoleMenu> 自动拥有 CRUD */
@Mapper
public interface RoleMenuMapper extends BaseMapper<RoleMenu> {
}
