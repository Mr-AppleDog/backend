package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.Menu;
import org.apache.ibatis.annotations.Mapper;

/** 菜单/权限 Mapper — extends BaseMapper<Menu> 自动拥有 CRUD */
@Mapper
public interface MenuMapper extends BaseMapper<Menu> {
}
