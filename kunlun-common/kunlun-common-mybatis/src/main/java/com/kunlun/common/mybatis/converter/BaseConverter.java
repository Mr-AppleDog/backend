package com.kunlun.common.mybatis.converter;

import org.mapstruct.BeanMapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.control.DeepClone;

import java.util.List;

/**
 * 对象映射基类 — MapStruct Converter 的通用契约
 *
 * 泛型参数：
 *   D → DTO   操作入参（创建/修改）
 *   E → Entity 实体（持久化模型）
 *
 * ⚠️ 只管 DTO ↔ Entity 这对最规整的转换，不绑 VO：
 *   - toEntity / toDto：单体转换（创建/更新/反向）
 *   - 集合版：List 批量转换（高频场景，省 stream）
 *   - partialUpdate：部分更新（非空字段覆盖到已有 Entity，更新场景用）
 *   - clone / cloneList：深拷贝（编辑前快照、缓存对象拷贝等按需用）
 *   - VO 转换由子类按场景自由声明（toVO / toTreeVO / toLoginVO ...）
 *     → 一个 Entity 往往对应多种 VO，绑进基类是伪复用
 *
 * ⚠️ 子 Converter 写法：
 *   @Mapper
 *   public interface TenantConverter extends BaseConverter<TenantCreateDTO, Tenant> {
 *       TenantConverter INSTANCE = Mappers.getMapper(TenantConverter.class);
 *       // toEntity / toDto / 集合版 / partialUpdate / clone 已继承，无需重写
 *       // 只写自己特有的：toVO、toUpdateEntity、@Mapping、@AfterMapping
 *   }
 *
 * ⚠️ 关键约束（MapStruct 机制）：
 *   1. BaseConverter 不加 @Mapper — 只是方法声明的"契约"，不是映射器本身
 *      → MapStruct 只为加了 @Mapper 的具体子接口生成 Impl，不为泛型基类生成
 *   2. BaseConverter 不写 INSTANCE — 泛型接口，Mappers.getMapper(BaseConverter.class)
 *      拿不到具体泛型实参会失败 → INSTANCE 只能在每个具体子 Converter 里各写一遍
 *   3. 子接口 extends BaseConverter 后，MapStruct 会在子 Impl 里实现继承来的所有方法
 *      → 调用 XxxConverter.INSTANCE.toEntity(dto) 正常工作
 *
 * ⚠️ 为什么放 kunlun-common-mybatis：
 *   和 BaseEntity / BaseCriteria 同模块 — "基类跟职责走，基类在 mybatis"（CLAUDE.md 既有规范）
 *   基类用泛型 D/E 避开对具体 DTO 的依赖，不引入跨模块耦合
 *
 * ⚠️ 命名注意：不能叫 BaseMapper（与 MyBatis-Plus 的 BaseMapper 撞名）→ 用 BaseConverter
 */
public interface BaseConverter<D, E> {

    /**
     * DTO → Entity（创建场景）
     * 同名字段直接拷贝；默认值/加密/计算字段由 Service 调完后补充
     */
    E toEntity(D dto);

    /**
     * Entity → DTO（反向转换，偶有需要）
     * 同名字段直接拷贝；不同名字段由子类用 @Mapping 覆盖
     */
    D toDto(E entity);

    /**
     * DTO 集合 → Entity 集合（批量创建/批量校验场景）
     * 省去 stream().map(toEntity).toList() 的样板代码
     */
    List<E> toEntity(List<D> dtoList);

    /**
     * Entity 集合 → DTO 集合（批量查询输出场景）
     */
    List<D> toDto(List<E> entityList);

    /**
     * 部分更新 — 把 source 非空字段覆盖到 target（更新场景）
     * @BeanMapping(IGNORE) → source 为 null 的字段不覆盖 target（保留 target 原值）
     * @param source  来源对象（取其非空字段）
     * @param target  目标对象（已有 Entity，被原地修改）
     * @return 修改后的 target
     *
     * ⚠️ 这是 Entity → Entity 的部分更新；DTO → Entity 更新由子类自加 toUpdateEntity(D, @MappingTarget E)
     *    （因为 DTO 类型各异，基类泛型 D 无法直接覆盖到 E 的更新场景，子类按需声明）
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    E partialUpdate(E source, @MappingTarget E target);

    /**
     * 深拷贝（按需使用 — 编辑前快照、缓存对象拷贝等）
     * @BeanMapping(DeepClone) → 嵌套对象也复制，不是引用拷贝
     */
    @BeanMapping(mappingControl = DeepClone.class, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    E clone(E source);

    /**
     * 集合深拷贝（按需使用）
     */
    @BeanMapping(mappingControl = DeepClone.class, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    List<E> cloneList(List<E> source);
}
