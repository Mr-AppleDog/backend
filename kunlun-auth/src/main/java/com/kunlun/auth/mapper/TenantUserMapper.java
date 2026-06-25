package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.TenantUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户用户 Mapper — extends BaseMapper<TenantUser> 自动拥有 CRUD
 *   insert / deleteById / updateById / selectById / selectList ...
 * 具体方法用 LambdaQueryWrapper（在 Service 里），这里不用写 SQL
 */
@Mapper
public interface TenantUserMapper extends BaseMapper<TenantUser> {
}
