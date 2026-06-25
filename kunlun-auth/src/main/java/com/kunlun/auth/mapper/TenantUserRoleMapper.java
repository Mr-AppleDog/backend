package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.TenantUserRole;
import org.apache.ibatis.annotations.Mapper;

/** 租户用户-角色关联 Mapper — extends BaseMapper<TenantUserRole> 自动拥有 CRUD */
@Mapper
public interface TenantUserRoleMapper extends BaseMapper<TenantUserRole> {
}
