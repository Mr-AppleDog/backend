package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.Menu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 菜单/权限 Mapper — extends BaseMapper<Menu> 自动拥有 CRUD
 *
 * ⚠️ selectTemplateMenus：查平台菜单模板（tenant_id=0），用 @InterceptorIgnore 绕租户隔离
 */
@Mapper
public interface MenuMapper extends BaseMapper<Menu> {

    /**
     * 查平台菜单模板（tenant_id=0）— 绕过租户拦截器
     *
     * ⚠️ @InterceptorIgnore(tenantLine="true") → 不拼 WHERE tenant_id=? → 能查到 tenant_id=0 的模板
     * ⚠️ ORDER BY parent_id, sort → 复制时父先于子（保证 idMap 已有父的新 id，便于重设 ancestors）
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM sys_menu WHERE tenant_id = 0 AND is_deleted = 0 ORDER BY parent_id, sort")
    List<Menu> selectTemplateMenus();
}
