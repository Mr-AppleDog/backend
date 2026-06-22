package com.kunlun.auth.model.criteria;

import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import com.kunlun.auth.model.entity.User;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户查询条件 — 前端传搜索参数 → Spring 自动绑定到这个对象
 * → QueryBuilder.build(userCriteria) → 自动生成 QueryWrapper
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
public class UserCriteria extends BaseCriteria<User> {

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
}
