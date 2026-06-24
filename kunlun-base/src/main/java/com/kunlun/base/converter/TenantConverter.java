package com.kunlun.base.converter;

import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantRegisterDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

/**
 * 租户对象映射 — Entity ↔ VO / DTO → Entity
 *
 * ⚠️ extends BaseConverter<TenantCreateDTO, Tenant>
 *    → toEntity/toDto/集合/partialUpdate/clone 已继承
 *    → 更新走 BaseServiceImpl.updateById（内部 partialUpdate），不再需要 toUpdateEntity
 *    → 本接口只写 Tenant 特有的：toVO（单体+集合）、toEntity(TenantRegisterDTO)、toEntity(TenantUpdateDTO)
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface TenantConverter extends BaseConverter<TenantCreateDTO, Tenant> {

    /** 静态单例 */
    TenantConverter INSTANCE = Mappers.getMapper(TenantConverter.class);

    /** Entity → VO（查询输出，单体）— Tenant 特有 */
    TenantVO toVO(Tenant tenant);

    /** Entity 集合 → VO 集合（列表查询输出） */
    List<TenantVO> toVO(List<Tenant> tenantList);

    /**
     * 注册入参 → Entity（TenantRegisterDTO，第二种 DTO）
     * 同名字段（tenantName/tenantCode/contactName/contactPhone）自动拷贝
     * admin* 字段不映射到 Tenant → IGNORE；配额/licenseType/expireTime/status 由 Service 补
     */
    Tenant toEntity(TenantRegisterDTO dto);

    /**
     * 更新 DTO → 新 Entity（第三种 DTO，基类 updateById 内部用 partialUpdate 覆盖到 existing）
     * ⚠️ tenantCode 不在 TenantUpdateDTO → 不会被覆盖（保留原值，"不可改"靠 DTO 不含该字段）
     */
    Tenant toEntity(TenantUpdateDTO dto);
}
