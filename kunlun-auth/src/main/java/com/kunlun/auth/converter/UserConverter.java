package com.kunlun.auth.converter;

import com.kunlun.auth.api.dto.TenantInitDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 用户对象映射
 *
 * ⚠️ extends BaseConverter<RegisterDTO, User>
 *    → toEntity/toDto/集合/partialUpdate/clone 已继承
 *    → 本接口特有：toLoginVO + toUserInfoVO（User 有两种 VO，都子类自声明）
 *
 * ⚠️ 字段不同名用 @Mapping(source, target) 声明
 * ⚠️ 非实体字段（token / roles / permissions）不在 Converter 处理 → Service 补
 * ⚠️ 密码加密不在 Converter 处理 → Service 调完 Converter 再覆盖 password
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明（-A 选项会被 javac 丢弃，注解属性可靠生效）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface UserConverter extends BaseConverter<RegisterDTO, User> {

    UserConverter INSTANCE = Mappers.getMapper(UserConverter.class);

    /**
     * 登录返回 VO — token 由 Service 补
     * @Mapping(source = "id", target = "userId")      → User.id → LoginVO.userId
     * @Mapping(source = "realName", target = "userName") → User.realName → LoginVO.userName
     * token 字段不映射（source 没有对应）→ 默认 null → Service set
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    LoginVO toLoginVO(User user);

    /**
     * 用户信息 VO — roles/permissions 由 Service 补
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    UserInfoVO toUserInfoVO(User user);

    /**
     * 初始化入参 → User（TenantInitDTO 是第二种入参）
     * 同名字段自动拷贝：username/password/realName/phone/email（tenantId 同名也会拷贝，Service 再显式 set 覆盖）
     * 密码加密不在 Converter 处理 → Service 调完 Converter 再覆盖 password（规则7）
     */
    User toEntity(TenantInitDTO dto);

    /**
     * 更新入参 → User（非空字段覆盖，密码/审计字段 IGNORE）
     * UserUpdateDTO 字段为 null 的不覆盖 → 支持部分更新
     */
    void partialUpdate(UserUpdateDTO dto, @MappingTarget User user);
}
