package com.kunlun.common.mybatis.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.ResultCode;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;

/**
 * Service实现基类 — 所有业务Service实现类继承此类
 *
 * 继承 ServiceImpl<M, T> → 自动拥有IService所有方法的实现
 *   M = Mapper类型（如 UserMapper）
 *   T = 实体类型（如 User）
 *
 * 子类只需实现业务方法 + getConverter()：
 *   @Service
 *   public class UserServiceImpl extends BaseServiceImpl<UserMapper, User>
 *                                 implements UserService {
 *       @Override
 *       public BaseConverter<?, User> getConverter() { return UserConverter.INSTANCE; }
 *       public User findByUsername(String username) { ... }  ← 业务方法实现
 *       // save / getById / list / page ... ← 继承自ServiceImpl，不用重写
 *   }
 *
 * ⚠️ 本类为 abstract（有 abstract getConverter），子类必须实现 getConverter 返回各自 Converter
 *
 * ⚠️ 统一更新 updateById(id, patch)：
 *   查 existing → clone(patch) → partialUpdate 非空覆盖 → updateById 持久化 → 返回 clone
 *   融会贯通 JPA 版 updateById 范式，适配 MyBatis-Plus
 *   子类 updateXxx 统一调 updateById(id, Converter.INSTANCE.toEntity(dto))
 *
 * ⚠️ 子类必须同时 implements 对应的接口：
 *   UserServiceImpl extends BaseServiceImpl<UserMapper, User> implements UserService
 */
public abstract class BaseServiceImpl<M extends BaseMapper<T>, T> extends ServiceImpl<M, T> implements BaseService<T> {

    /** 子类提供 Converter（partialUpdate/clone 用，updateById 内部使用） */
    public abstract BaseConverter<?, T> getConverter();

    /**
     * 统一更新 — 融会贯通 JPA 版 updateById，适配 MyBatis-Plus
     *
     * 流程：查 existing → clone(patch) 防污染 → partialUpdate 非空覆盖 → updateById 持久化 → 返回 clone
     *
     * ⚠️ updateById(Serializable, T) 两参，与 MyBatis-Plus IService.updateById(T) 单参重载，不冲突
     * ⚠️ 内部 updateById(updated) 调单参（MyBatis-Plus），不递归
     * ⚠️ 未找到用固定 ResultCode.NOT_FOUND（简化，子类不再提供 notFoundErrorCode）
     *
     * @param id    更新目标 ID
     * @param patch 含更新字段的 Entity（DTO 转 Entity 后传入，缺字段为 null 会被 partialUpdate 跳过）
     * @return 更新后的 Entity（深拷贝）
     */
    @Transactional(rollbackFor = Exception.class)
    public T updateById(Serializable id, T patch) {
        T before = getById(id);
        BizAssert.notNull(before, ResultCode.NOT_FOUND);
        BaseConverter<?, T> c = getConverter();
        T updated = c.partialUpdate(c.clone(patch), before);
        updateById(updated);
        return c.clone(updated);
    }
}
