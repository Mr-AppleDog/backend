package com.kunlun.base.model.criteria;

import com.kunlun.base.model.entity.Tenant;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户查询条件 — 平台管理员搜索租户
 *
 * ⚠️ extends BaseCriteria<Tenant> + @Query注解 → QueryBuilder自动拼条件
 * ⚠️ sys_tenant 是 IGNORE_TENANT_TABLE → 查询不受租户隔离 → 平台管理员看全部
 */
@Data
@EqualsAndHashCode(callSuper = false)
@QueryOrder(column = "create_time", desc = true)
public class TenantCriteria extends BaseCriteria<Tenant> {

    /** 租户名称模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String tenantName;

    /** 租户编码精确搜索 */
    @Query(type = QueryType.EQ)
    private String tenantCode;

    /** 状态筛选 — 0=正常 1=暂停 2=过期 */
    @Query(type = QueryType.EQ)
    private Integer status;

    /** 许可证类型筛选 */
    @Query(type = QueryType.EQ)
    private Integer licenseType;

    /** 按套餐ID筛选（平台级查询：哪些租户用了某套餐） */
    @Query(type = QueryType.EQ)
    private Long planId;

    /** 联系人模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String contactName;
}
