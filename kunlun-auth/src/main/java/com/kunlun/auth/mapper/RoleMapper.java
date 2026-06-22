package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.Role;
import org.apache.ibatis.annotations.Mapper;

/** 角色 Mapper — extends BaseMapper<Role> 自动拥有 CRUD */
@Mapper
public interface RoleMapper extends BaseMapper<Role> {
}
