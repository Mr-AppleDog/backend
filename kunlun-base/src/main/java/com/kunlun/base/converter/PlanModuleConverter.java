package com.kunlun.base.converter;

import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.entity.PlanModule;
import com.kunlun.base.model.vo.PlanModuleVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

/**
 * 套餐-模块矩阵对象映射
 * toEntity/toDto/集合/partialUpdate/clone 从基类继承
 * 本接口只写 toVO（单体+集合）
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明（-A 选项会被 javac 丢弃，注解属性可靠生效）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PlanModuleConverter extends BaseConverter<PlanModuleDTO, PlanModule> {

    PlanModuleConverter INSTANCE = Mappers.getMapper(PlanModuleConverter.class);

    PlanModuleVO toVO(PlanModule planModule);

    List<PlanModuleVO> toVO(List<PlanModule> planModuleList);
}
