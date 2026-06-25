package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 租户角色对象映射 — 纯继承基类，无特有逻辑
 *
 * ⚠️ extends BaseConverter<RoleCreateDTO, TenantRole>
 *    → toEntity/toDto/集合/partialUpdate/clone 全部继承
 *
 * ⚠️ TenantRole 暂无独立 VO（接口直接返回 Entity），所以没有 toVO 方法
 *    → 以后若有 RoleVO，子类加 toVO(TenantRole) 方法即可
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明（-A 选项会被 javac 丢弃，注解属性可靠生效）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface TenantRoleConverter extends BaseConverter<RoleCreateDTO, TenantRole> {

    TenantRoleConverter INSTANCE = Mappers.getMapper(TenantRoleConverter.class);
}
