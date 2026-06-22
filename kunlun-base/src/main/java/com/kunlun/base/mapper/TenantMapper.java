package com.kunlun.base.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.base.model.entity.Tenant;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户 Mapper — 和 auth 模块同模式
 */
@Mapper
public interface TenantMapper extends BaseMapper<Tenant> {
}
