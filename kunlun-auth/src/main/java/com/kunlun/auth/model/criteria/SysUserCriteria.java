package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台用户查询条件 — hotfix07 扩展：从仅登录精确查 username，补齐列表搜索字段
 *
 * ⚠️ 照 TenantUserCriteria 双字段方案：
 *   username      = LIKE_RIGHT（列表前缀搜索，前端 ?username=ad 匹配 admin）
 *   usernameExact = EQ（登录精确查，平台全局唯一，selectOne 不报错）
 *   两个职责分离，互不干扰（loadPlatform 用 usernameExact，列表用 username）
 *
 * ⚠️ 不放 tenantId（sys_user 无 tenant_id 列，平台域不隔离）
 */
@Data
@EqualsAndHashCode(callSuper = false)
@QueryOrder(column = "create_time", desc = true)
public class SysUserCriteria extends BaseCriteria<SysUser> {

    /** 用户名前缀搜索（列表搜索用） */
    @Query(type = QueryType.LIKE_RIGHT)
    private String username;

    /** 用户名精确匹配（登录用，内部字段，前端列表不传） */
    @Query(type = QueryType.EQ, column = "username")
    private String usernameExact;

    /** 姓名模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String realName;

    /** 手机号精确匹配 */
    @Query(type = QueryType.EQ)
    private String phone;

    /** 邮箱精确匹配（登录按 email 查） */
    @Query(type = QueryType.EQ)
    private String email;

    /** 状态精确匹配 */
    @Query(type = QueryType.EQ)
    private Integer status;
}
