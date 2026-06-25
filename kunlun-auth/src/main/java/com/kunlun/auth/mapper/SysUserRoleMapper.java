package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.SysUserRole;
import org.apache.ibatis.annotations.Mapper;

/** 平台 用户-角色关联 Mapper — 操作 sys_user_role 表（无 tenant_id，平台域） */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {
}
