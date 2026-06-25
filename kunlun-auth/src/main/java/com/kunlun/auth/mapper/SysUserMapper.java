package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台用户 Mapper — 操作 sys_user 表（无 tenant_id，平台域）
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}
