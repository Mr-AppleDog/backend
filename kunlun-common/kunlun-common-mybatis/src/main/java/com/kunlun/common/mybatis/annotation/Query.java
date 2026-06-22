package com.kunlun.common.mybatis.annotation;

import com.kunlun.common.mybatis.enums.QueryType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 查询策略注解 — 标注在 Criteria 字段上，声明该字段的查询方式
 *
 * QueryBuilder 读取此注解 → 自动将字段值拼成 QueryWrapper 条件
 *
 * 用法：
 *   @Query(type = EQ)     private Integer status;        → WHERE status = ?
 *   @Query(type = LIKE)   private String realName;       → WHERE real_name LIKE '%?%'
 *   @Query(type = BETWEEN, column = "create_time")
 *                          private LocalDateTime startTime; → WHERE create_time BETWEEN ? AND ?
 *
 * ⚠️ column 默认值：
 *   不写 column → 自动用字段名驼峰转下划线：realName → real_name
 *   写 column → 用指定的列名 → BETWEEN 等需要映射到不同列时用
 *
 * ⚠️ ignoreNull / ignoreBlank：
 *   默认 true → 字段值为 null 或空字符串时不拼条件
 *   → 前端没传这个参数 → 不拼 WHERE → 不影响其他条件
 *   → 设为 false → 即使为 null 也拼条件（如 IS_NULL 查空值记录）
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Query {

    /** 查询类型 */
    QueryType type() default QueryType.EQ;

    /** 映射到数据库列名（默认自动驼峰转下划线） */
    String column() default "";

    /** null 值是否跳过（默认跳过 — 不拼条件） */
    boolean ignoreNull() default true;

    /** 空字符串是否跳过（默认跳过 — LIKE 时不拼 WHERE name LIKE '%%'） */
    boolean ignoreBlank() default true;
}
