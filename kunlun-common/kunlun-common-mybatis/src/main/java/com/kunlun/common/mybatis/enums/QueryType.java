package com.kunlun.common.mybatis.enums;

/**
 * 查询类型枚举 — @Query 注解的 type 属性取值
 *
 * 每种类型对应 QueryWrapper 的一个条件方法：
 *   EQ → wrapper.eq(column, value)          精确匹配
 *   LIKE → wrapper.like(column, value)       模糊匹配（%value%）
 *   BETWEEN → wrapper.between(column, start, end)  范围查询
 *   ...
 */
public enum QueryType {

    /** 精确匹配：WHERE column = value */
    EQ,

    /** 不等于：WHERE column != value */
    NE,

    /** 模糊匹配：WHERE column LIKE '%value%' */
    LIKE,

    /** 左模糊：WHERE column LIKE '%value'（匹配后缀） */
    LIKE_LEFT,

    /** 右模糊：WHERE column LIKE 'value%'（匹配前缀） */
    LIKE_RIGHT,

    /** 范围查询：WHERE column BETWEEN start AND end（需配对字段） */
    BETWEEN,

    /** 包含：WHERE column IN (a, b, c) */
    IN,

    /** 大于等于：WHERE column >= value */
    GE,

    /** 小于等于：WHERE column <= value */
    LE,

    /** 大于：WHERE column > value */
    GT,

    /** 小于：WHERE column < value */
    LT,

    /** 为空：WHERE column IS NULL（值为 true 时才拼） */
    IS_NULL,

    /** 不为空：WHERE column IS NOT NULL（值为 true 时才拼） */
    IS_NOT_NULL
}
