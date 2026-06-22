package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.UserRole;
import org.apache.ibatis.annotations.Mapper;

/** 用户-角色关联 Mapper — extends BaseMapper<UserRole> 自动拥有 CRUD */
@Mapper
public interface UserRoleMapper extends BaseMapper<UserRole> {
}
