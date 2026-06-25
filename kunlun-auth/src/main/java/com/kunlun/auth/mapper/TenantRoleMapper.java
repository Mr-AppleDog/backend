package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.TenantRole;
import org.apache.ibatis.annotations.Mapper;

/** 租户角色 Mapper — extends BaseMapper<TenantRole> 自动拥有 CRUD */
@Mapper
public interface TenantRoleMapper extends BaseMapper<TenantRole> {
}
