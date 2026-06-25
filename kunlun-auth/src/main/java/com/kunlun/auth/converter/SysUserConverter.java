package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 平台用户对象映射 — hotfix07 扩展：从仅 toUserInfoVO，补齐创建/更新映射
 *
 * ⚠️ 改 extends BaseConverter<RegisterDTO, SysUser>：
 *   → toEntity(RegisterDTO)/toDto/集合/partialUpdate(SysUser,SysUser)/clone 已继承
 *   → SysUserServiceImpl.getConverter() 可返回 INSTANCE（类型匹配 BaseConverter<?, SysUser>）
 *   → RegisterDTO 字段与平台用户创建入参一致，复用不新建 SysUserCreateDTO（与 TenantUserConverter 绑 RegisterDTO 对称）
 *
 * ⚠️ 密码加密不在 Converter 处理 → Service 调完 toEntity 再覆盖 password（规则7）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface SysUserConverter extends BaseConverter<RegisterDTO, SysUser> {

    SysUserConverter INSTANCE = Mappers.getMapper(SysUserConverter.class);

    /**
     * 平台用户信息 VO — roles/permissions 由 Service 补
     * @Mapping(source = "id", target = "userId")      → SysUser.id → UserInfoVO.userId
     * @Mapping(source = "realName", target = "userName") → SysUser.realName → UserInfoVO.userName
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    UserInfoVO toUserInfoVO(SysUser user);

    /**
     * 更新入参 → SysUser（非空字段覆盖，密码/审计字段 IGNORE）
     * UserUpdateDTO 字段为 null 的不覆盖 → 支持部分更新
     */
    void partialUpdate(UserUpdateDTO dto, @MappingTarget SysUser user);
}
