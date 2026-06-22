package com.kunlun.common.core.exception;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.common.core.response.IErrorCode;

import java.util.Objects;


public class BizAssert {

    // ===== A. 简便方法 — 自动使用默认 ResultCode =====

    /**
     * 断言对象不为null
     * 默认码：NOT_FOUND（404） — "找不到"是最常见的null场景
     *
     * 用法：BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND)
     */
    public static void notNull(Object obj, IErrorCode errorCode) {
        isTrue(ObjectUtil.isNotEmpty(obj), errorCode);
    }

    /**
     * 断言对象为null — 和 notNull() 对称
     * 用法：BizAssert.isNull(existing, SaasErrorCode.TENANT_CODE_EXISTS)
     *   → existing 不为 null → 说明已被占用 → 抛异常
     *
     * ⚠️ 规则4（禁止手写判空）：
     *   ❌ if (existing != null) { throw ... }      ← 手写判空
     *   ✅ BizAssert.isNull(existing, errorCode)     ← Hutool 工具类封装
     */
    public static void isNull(Object obj, IErrorCode errorCode) {
        isTrue(ObjectUtil.isNull(obj), errorCode);
    }

    /**
     * 断言字符串不为空（null、""、"   "都算空）
     * 默认码：BAD_REQUEST（400） — 参数为空是客户端错误
     *
     * 用法：BizAssert.notEmpty(name, AuthErrorCode.NAME_EMPTY)
     */
    public static void notEmpty(String str, IErrorCode errorCode) {
        isTrue(StrUtil.isNotBlank(str), errorCode);
    }

    /**
     * 断言集合不为空（null或size=0都算空）
     * 默认码：NOT_FOUND（404） — 查询结果为空
     *
     * 用法：BizAssert.notEmpty(list, SaasErrorCode.SUBSCRIPTION_LIST_EMPTY)
     */
    public static void notEmpty(java.util.Collection<?> collection, IErrorCode errorCode) {
        isTrue(CollUtil.isNotEmpty(collection), errorCode);
    }

    /**
     * 断言Map不为空
     * 默认码：NOT_FOUND（404）
     */
    public static void notEmpty(java.util.Map<?, ?> map, IErrorCode errorCode) {
        isTrue(MapUtil.isNotEmpty(map), errorCode);
    }

    /**
     * 断言条件为true
     * 默认码：FAIL（500） — 通用失败
     *
     * 用法：BizAssert.isTrue(amount > 0, SaasErrorCode.AMOUNT_INVALID)
     */
    public static void isTrue(boolean condition, IErrorCode errorCode) {
        if (!condition) {
            throw new BaseException(errorCode);
        }
    }

    /**
     * 断言条件为false（和isTrue相反）
     * 默认码：FAIL（500）
     *
     * 用法：BizAssert.isFalse(order.isPaid(), AuthErrorCode.ORDER_ALREADY_PAID)
     */
    public static void isFalse(boolean condition, IErrorCode errorCode) {
        isTrue(!condition, errorCode);
    }

    // ===== C. 对象相等断言 =====

    /**
     * 断言两个对象相等
     * 默认码：BAD_REQUEST（400）
     *
     * 用法：BizAssert.equals(inputPassword, dbPassword, AuthErrorCode.PASSWORD_WRONG)
     */
    public static void equals(Object a, Object b, IErrorCode errorCode) {
        isTrue(Objects.equals(a, b), errorCode);
    }

    /**
     * 断言两个对象不相等
     * 默认码：REPEAT_REQUEST（601）
     *
     * 用法：BizAssert.notEquals(newName, oldName, SaasErrorCode.NAME_SAME_AS_OLD)
     */
    public static void notEquals(Object a, Object b, IErrorCode errorCode) {
        isTrue(!Objects.equals(a, b), errorCode);
    }
}
