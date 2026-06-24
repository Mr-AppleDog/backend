package com.kunlun.base.converter;

import com.kunlun.base.model.dto.PlanCreateDTO;
import com.kunlun.base.model.dto.PlanUpdateDTO;
import com.kunlun.base.model.entity.Plan;
import com.kunlun.base.model.vo.PlanVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;

/**
 * 套餐对象映射 — Entity ↔ VO / DTO → Entity
 *
 * ⚠️ extends BaseConverter<PlanCreateDTO, Plan>
 *    → toEntity/toDto/集合/partialUpdate/clone 已继承
 *    → 更新走 BaseServiceImpl.updateById（内部 partialUpdate），不再需要 toUpdateEntity
 *    → 本接口只写 Plan 特有的：toVO（单体+集合）、toEntity(PlanUpdateDTO)
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PlanConverter extends BaseConverter<PlanCreateDTO, Plan> {

    PlanConverter INSTANCE = Mappers.getMapper(PlanConverter.class);

    PlanVO toVO(Plan plan);

    List<PlanVO> toVO(List<Plan> planList);

    /**
     * 更新 DTO → 新 Entity（基类 updateById 内部用 partialUpdate 覆盖到 existing）
     * ⚠️ planCode 不在 PlanUpdateDTO → 不会被覆盖（保留原值，"不可改"靠 DTO 不含该字段）
     */
    Plan toEntity(PlanUpdateDTO dto);
}
