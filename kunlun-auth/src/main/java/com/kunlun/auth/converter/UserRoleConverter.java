package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.UserRoleDTO;
import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 用户-角色关联表对象映射 — 纯继承基类
 *
 * ⚠️ extends BaseConverter<UserRoleDTO, UserRole>（D=DTO, E=Entity）
 *    → 仅为满足 BaseServiceImpl.abstract getConverter()
 *    → 关联表无 update 场景，不实际使用其方法
 *    → D≠E 避免 toEntity(D)/toDto(E)/clone(E) 签名重合的 MapStruct 歧义
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface UserRoleConverter extends BaseConverter<UserRoleDTO, UserRole> {

    UserRoleConverter INSTANCE = Mappers.getMapper(UserRoleConverter.class);
}
