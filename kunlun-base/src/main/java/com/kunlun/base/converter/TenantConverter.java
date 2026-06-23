package com.kunlun.base.converter;

import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantRegisterDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

/**
 * 租户对象映射 — Entity ↔ VO / DTO → Entity
 *
 * ⚠️ extends BaseConverter<TenantCreateDTO, Tenant>
 *    → toEntity/toDto/集合/partialUpdate/clone/cloneList 已从基类继承，无需重写
 *    → 本接口只写 Tenant 特有的：toVO（单体+集合）、toUpdateEntity
 *
 * ⚠️ MapStruct 在编译期生成 TenantConverterImpl（实现这些方法，含继承来的）
 * ⚠️ @Mapper 的 componentModel 默认 "default" → 用 INSTANCE 静态字段，不进 Spring 容器
 *    （Converter 无状态，没必要注册成 Bean）
 *
 * ⚠️ unmappedTargetPolicy/unmappedSourcePolicy = IGNORE 在 @Mapper 注解上声明
 *    （-A 选项会被 javac 判为"未识别处理器"丢弃，注解属性才可靠生效）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface TenantConverter extends BaseConverter<TenantCreateDTO, Tenant> {

    /** 静态单例 — 所有调用走 TenantConverter.INSTANCE.xxx() */
    TenantConverter INSTANCE = Mappers.getMapper(TenantConverter.class);

    /**
     * Entity → VO（查询输出，单体）— Tenant 特有
     * 字段完全同名 → 无需 @Mapping
     */
    TenantVO toVO(Tenant tenant);

    /**
     * Entity 集合 → VO 集合（列表查询输出）— Tenant 特有
     * 省去 stream().map(toVO).toList()
     */
    List<TenantVO> toVO(List<Tenant> tenantList);

    /**
     * 注册入参 → Entity（TenantRegisterDTO 是第三种 DTO，仅租户信息四字段同名）
     * 同名字段（tenantName/tenantCode/contactName/contactPhone）自动拷贝
     * admin* 字段不映射到 Tenant（无对应字段）→ IGNORE 策略忽略
     * 配额/licenseType/expireTime/status 等业务默认值由 Service 补（规则7）
     */
    Tenant toEntity(TenantRegisterDTO dto);

    /**
     * 更新 DTO → 已有 Entity（非空字段覆盖）— Tenant 特有（TenantUpdateDTO 是第二种 DTO）
     * @BeanMapping(IGNORE) → DTO 为 null 的字段不覆盖 Entity（保留原值）
     * @MappingTarget → 在已有 Entity 上修改，不 new 新对象
     *
     * ⚠️ 用于 updateTenant：先 getById 拿到原 Entity → toUpdateEntity 把 DTO 非空字段覆盖上去
     * ⚠️ 行为差异：null 跳过；空串("")仍会覆盖（若要空串也跳过需 StrUtil 层处理，当前业务接受）
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void toUpdateEntity(TenantUpdateDTO dto, @MappingTarget Tenant tenant);
}
