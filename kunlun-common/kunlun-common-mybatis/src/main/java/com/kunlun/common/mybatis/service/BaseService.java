package com.kunlun.common.mybatis.service;

import com.baomidou.mybatisplus.extension.service.IService;

/**
 * Service接口基类 — 所有业务Service接口继承此接口
 *
 * 继承 IService<T> → 自动拥有所有基础CRUD方法：
 *   save / saveBatch / saveOrUpdate
 *   removeById / removeByIds / removeByMap
 *   updateById / update / updateBatchById
 *   getById / getOne / list / listByIds
 *   page / count / exists
 *
 * 子类只需定义业务方法：
 *   public interface UserService extends BaseService<User> {
 *       User findByUsername(String username);  ← 业务方法
 *       // save / getById / list / page ... ← 继承自IService
 *   }
 *
 * 为什么要有 BaseService？
 *   1. 统一命名 → 所有Service接口都继承BaseService → 一致性
 *   2. 未来扩展 → 可以在这里加通用方法签名（如 getWithTenant、listByTenant）
 *   3. 语义明确 → extends BaseService<User> → 一看就知道这是Service层
 */
public interface BaseService<T> extends IService<T> {
}
