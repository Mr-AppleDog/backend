package com.kunlun.common.mybatis.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 排序注解容器 — @QueryOrder 可重复标注时的隐式容器
 * （Java @Repeatable 要求提供容器注解）
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface QueryOrders {
    QueryOrder[] value();
}
