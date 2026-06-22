package com.kunlun.common.mybatis.criteria;

import java.lang.reflect.ParameterizedType;

/**
 * Criteria 基类 — 子类声明泛型参数即可自动解析实体类型
 *
 * 用法：
 *   public class UserCriteria extends BaseCriteria<User> { ... }
 *   → BaseCriteria 构造时自动解析 User.class
 *   → QueryBuilder.build(userCriteria) 不需要手动传实体类
 *
 * ⚠️ 泛型解析原理：
 *   getClass().getGenericSuperclass() → 获取 BaseCriteria<User> 的签名
 *   → ParameterizedType.getActualTypeArguments()[0] → 取出 User
 *   → MyBatis-Plus 的 ServiceImpl 也是用这个技巧解析 M 和 T 的类型
 *
 * ⚠️ 限制：
 *   子类必须直接继承 BaseCriteria<T>，不能有中间泛型层
 *   → UserCriteria extends BaseCriteria<User> ✅
 *   → UserCriteria extends SomeMiddleClass<User> ❌（中间层会阻断解析）
 */
public abstract class BaseCriteria<T> {

    private final Class<T> entityClass;

    protected BaseCriteria() {
        // 从子类的泛型签名解析 T → User.class
        this.entityClass = (Class<T>) ((ParameterizedType)
                getClass().getGenericSuperclass()).getActualTypeArguments()[0];
    }

    /** 获取实体类型 → QueryBuilder 用这个创建 QueryWrapper<T> */
    public Class<T> getEntityClass() {
        return entityClass;
    }
}
