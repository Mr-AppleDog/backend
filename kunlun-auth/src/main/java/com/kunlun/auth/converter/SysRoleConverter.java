package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.SysRoleCreateDTO;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 平台角色对象映射 — 同构 RoleConverter，纯继承基类
 *
 * ⚠️ extends BaseConverter<SysRoleCreateDTO, SysRole>
 *    → toEntity/toDto/集合/partialUpdate/clone 全部继承
 *    SysRole 暂无独立 VO（接口直接返回 Entity），无 toVO
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface SysRoleConverter extends BaseConverter<SysRoleCreateDTO, SysRole> {

    SysRoleConverter INSTANCE = Mappers.getMapper(SysRoleConverter.class);
}
