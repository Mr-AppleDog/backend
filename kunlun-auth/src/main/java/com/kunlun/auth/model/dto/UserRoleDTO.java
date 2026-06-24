package com.kunlun.auth.model.dto;

import lombok.Data;

/**
 * 用户-角色关联表 DTO
 *
 * ⚠️ 关联表无 update 场景，此 DTO 仅为满足 BaseConverter<D, E> 泛型：
 *    避免 D=E 时 toEntity(D)/toDto(E)/clone(E) 三个方法签名重合导致 MapStruct 歧义
 * 字段与 UserRole entity 同名，MapStruct 同名映射
 */
@Data
public class UserRoleDTO {

    private Long userId;

    private Long roleId;
}
