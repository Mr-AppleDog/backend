package com.kunlun.base.converter;

import com.kunlun.base.model.dto.PlanCreateDTO;
import com.kunlun.base.model.dto.PlanUpdateDTO;
import com.kunlun.base.model.entity.Plan;
import com.kunlun.base.model.vo.PlanVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

/**
 * 套餐对象映射 — Entity ↔ VO / DTO → Entity
 *
 * ⚠️ extends BaseConverter<PlanCreateDTO, Plan>
 *    → toEntity/toDto/集合/partialUpdate/clone 从基类继承
 *    → 本接口只写 Plan 特有的：toVO（单体+集合）、toUpdateEntity
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明（-A 选项会被 javac 丢弃，注解属性可靠生效）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PlanConverter extends BaseConverter<PlanCreateDTO, Plan> {

    PlanConverter INSTANCE = Mappers.getMapper(PlanConverter.class);

    PlanVO toVO(Plan plan);

    List<PlanVO> toVO(List<Plan> planList);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void toUpdateEntity(PlanUpdateDTO dto, @MappingTarget Plan plan);
}
