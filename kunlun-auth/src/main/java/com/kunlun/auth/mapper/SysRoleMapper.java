package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.SysRole;
import org.apache.ibatis.annotations.Mapper;

/** 平台角色 Mapper — 操作 sys_role 表（无 tenant_id，平台域） */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {
}
