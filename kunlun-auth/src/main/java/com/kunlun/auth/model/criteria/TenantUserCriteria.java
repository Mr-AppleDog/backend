package com.kunlun.auth.model.criteria;

import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import com.kunlun.auth.model.entity.TenantUser;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 租户用户查询条件 — 前端传搜索参数 → Spring 自动绑定到这个对象
 * → QueryBuilder.build(criteria) → 自动生成 QueryWrapper
 *
 * ⚠️ 字段名和前端参数名对应：
 *   前端传 ?status=0&realName=张 → Spring 自动填充 criteria.status=0, criteria.realName="张"
 *   → 不需要手动提取每个参数
 *
 * ⚠️ 只放"可搜索"的字段：
 *   不放 password → 不能按密码搜
 *   不放 isDeleted → 不对外暴露删除字段
 *   不放 tenantId → 租户拦截器自动加，不需要前端传
 */
@Data
@EqualsAndHashCode(callSuper = false)
@QueryOrder(column = "create_time", desc = true)
public class TenantUserCriteria extends BaseCriteria<TenantUser> {

    /** 状态精确匹配 */
    @Query(type = QueryType.EQ)
    private Integer status;

    /** 姓名模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String realName;

    /** 用户名前缀搜索（如搜 "ad" → 匹配 admin） */
    @Query(type = QueryType.LIKE_RIGHT)
    private String username;

    /** 创建时间范围 — 起 */
    @Query(type = QueryType.BETWEEN, column = "create_time")
    private LocalDateTime createTimeStart;

    /** 创建时间范围 — 止 */
    @Query(type = QueryType.BETWEEN, column = "create_time")
    private LocalDateTime createTimeEnd;

    /** 手机号精确匹配 */
    @Query(type = QueryType.EQ)
    private String phone;

    /** 邮箱精确匹配（登录按 email 查） */
    @Query(type = QueryType.EQ)
    private String email;

    // ===== 以下两个字段为登录认证内部用（D 阶段新增），前端列表搜索不传 =====
    // ⚠️ 前端若恶意传 tenantId：登录后查询拦截器会拼 WHERE tenant_id=当前租户，
    //    与 criteria 的 tenant_id AND 在一起 → 冲突查不到，不泄漏其他租户数据

    /** 内部用：登录按 (tenantId, username) 精确查（认证阶段拦截器放行，criteria 自拼 tenant_id） */
    @Query(type = QueryType.EQ)
    private Long tenantId;

    /** 内部用：登录精确匹配 username（username 字段是 LIKE_RIGHT 列表搜索用，登录需 EQ） */
    @Query(type = QueryType.EQ, column = "username")
    private String usernameExact;
}
