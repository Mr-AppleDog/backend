package com.kunlun.common.mybatis.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 排序注解 — 标注在 Criteria 类上，声明默认排序规则
 *
 * ⚠️ 为什么标注在类上而不是字段上？
 *   一个查询可能按多个字段排序 → 比如先按 sort ASC 再按 create_time DESC
 *   → 标注在类上 → 用数组 → 可以声明多个排序规则
 *
 * ⚠️ 可重复标注 → @QueryOrder 可以写多次：
 *   @QueryOrder(column = "sort", desc = false)
 *   @QueryOrder(column = "create_time", desc = true)
 *   public class MenuCriteria extends BaseCriteria<Menu> { ... }
 *   → ORDER BY sort ASC, create_time DESC
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(QueryOrders.class)
public @interface QueryOrder {

    /** 排序的数据库列名（如 "create_time"、"sort"） */
    String column();

    /** 是否降序（默认 false = 升序 ASC） */
    boolean desc() default false;
}
