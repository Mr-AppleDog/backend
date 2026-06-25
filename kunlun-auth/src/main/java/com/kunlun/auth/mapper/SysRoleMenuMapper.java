package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.SysRoleMenu;
import org.apache.ibatis.annotations.Mapper;

/** 平台 角色-菜单关联 Mapper — 操作 sys_role_menu 表（无 tenant_id，平台域） */
@Mapper
public interface SysRoleMenuMapper extends BaseMapper<SysRoleMenu> {
}
