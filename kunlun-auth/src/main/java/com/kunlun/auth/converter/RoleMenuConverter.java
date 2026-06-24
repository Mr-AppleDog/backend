package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.RoleMenuDTO;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 角色-菜单关联表对象映射 — 纯继承基类
 *
 * ⚠️ extends BaseConverter<RoleMenuDTO, RoleMenu>（D=DTO, E=Entity）
 *    → 仅为满足 BaseServiceImpl.abstract getConverter()
 *    → 关联表无 update 场景，不实际使用其方法
 *    → D≠E 避免 toEntity(D)/toDto(E)/clone(E) 签名重合的 MapStruct 歧义
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface RoleMenuConverter extends BaseConverter<RoleMenuDTO, RoleMenu> {

    RoleMenuConverter INSTANCE = Mappers.getMapper(RoleMenuConverter.class);
}
