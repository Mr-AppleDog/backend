package com.kunlun.common.mybatis.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * Service实现基类 — 所有业务Service实现类继承此类
 *
 * 继承 ServiceImpl<M, T> → 自动拥有IService所有方法的实现
 *   M = Mapper类型（如 UserMapper）
 *   T = 实体类型（如 User）
 *
 * 子类只需实现业务方法：
 *   @Service
 *   public class UserServiceImpl extends BaseServiceImpl<UserMapper, User>
 *                                 implements UserService {
 *       @Override
 *       public User findByUsername(String username) { ... }  ← 业务方法实现
 *       // save / getById / list / page ... ← 继承自ServiceImpl，不用重写
 *   }
 *
 * 为什么要有 BaseServiceImpl？
 *   1. 统一命名 → 所有ServiceImpl都继承BaseServiceImpl → 一致性
 *   2. 未来扩展 → 可以在这里加通用方法实现（如分页转换、租户查询）
 *   3. 减少重复 → ServiceImpl的泛型参数比较长 → BaseServiceImpl简化一点
 *
 * ⚠️ 子类必须同时 implements 对应的接口：
 *   UserServiceImpl extends BaseServiceImpl<UserMapper, User> implements UserService
 *   → 这样接口定义的业务方法 + 继承的CRUD方法 都有实现
 *
 * ⚠️ ServiceImpl<M, T> 的泛型参数：
 *   M = BaseMapper的子类 → 如 UserMapper extends BaseMapper<User>
 *   T = 实体类型 → 如 User extends BaseEntity
 *   → ServiceImpl内部用M调用Mapper方法 → 用T做类型约束
 */
public class BaseServiceImpl<M extends BaseMapper<T>, T> extends ServiceImpl<M, T> implements BaseService<T> {
}
