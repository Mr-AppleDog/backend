package com.kunlun.base.controller.v1;

import com.kunlun.base.model.criteria.PlanCriteria;
import com.kunlun.base.model.dto.PlanCreateDTO;
import com.kunlun.base.model.dto.PlanModuleDTO;
import com.kunlun.base.model.dto.PlanSubscribeDTO;
import com.kunlun.base.model.dto.PlanUpdateDTO;
import com.kunlun.base.model.vo.PlanVO;
import com.kunlun.base.service.PlanService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 套餐管理接口 — 平台管理员专用
 *
 * ⚠️ sys_plan / sys_plan_module 是平台级表 → 不受租户隔离
 * ⚠️ 当前权限为"登录即可"（Spring Security authenticated）→ 后续补 @PreAuthorize 限制平台管理员
 */
@Tag(name = "套餐管理", description = "套餐定义 + 功能矩阵（应用市场数据基础）")
@RestController
@RequiredArgsConstructor
public class PlanController {

    private final PlanService planService;

    @Operation(summary = "创建套餐")
    @AuditLog(module = "套餐", value = "创建套餐", type = OperationType.INSERT)
    @PostMapping("/v1/plan")
    public Result<Long> createPlan(@Valid @RequestBody PlanCreateDTO dto) {
        return Result.success(planService.createPlan(dto));
    }

    @Operation(summary = "更新套餐")
    @AuditLog(module = "套餐", value = "更新套餐", type = OperationType.UPDATE)
    @PutMapping("/v1/plan")
    public Result<Void> updatePlan(@Valid @RequestBody PlanUpdateDTO dto) {
        planService.updatePlan(dto);
        return Result.success();
    }

    @Operation(summary = "删除套餐（套餐下无租户才可删）")
    @AuditLog(module = "套餐", value = "删除套餐", type = OperationType.DELETE)
    @DeleteMapping("/v1/plan/{id}")
    public Result<Void> deletePlan(@PathVariable Long id) {
        planService.deletePlan(id);
        return Result.success();
    }

    @Operation(summary = "套餐详情（含模块矩阵）")
    @GetMapping("/v1/plan/{id}")
    public Result<PlanVO> getPlan(@PathVariable Long id) {
        return Result.success(planService.getPlanDetail(id));
    }

    @Operation(summary = "分页查询套餐列表")
    @GetMapping("/v1/plan/list")
    public Result<PageResult<PlanVO>> listPlans(PlanCriteria criteria,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(planService.listPlans(criteria, pageNum, pageSize));
    }

    @Operation(summary = "给套餐分配模块（功能矩阵全量替换）")
    @AuditLog(module = "套餐", value = "分配模块", type = OperationType.UPDATE)
    @PutMapping("/v1/plan/{id}/modules")
    public Result<Void> assignModules(@PathVariable Long id, @Valid @RequestBody List<PlanModuleDTO> modules) {
        planService.getPlanDetail(id); // 校验套餐存在
        planService.assignModules(id, modules);
        return Result.success();
    }

    @Operation(summary = "绑定套餐（首次选购）")
    @AuditLog(module = "套餐", value = "绑定套餐", type = OperationType.UPDATE)
    @PostMapping("/v1/plan/subscribe")
    public Result<Void> subscribePlan(@Valid @RequestBody PlanSubscribeDTO dto) {
        planService.subscribePlan(dto);
        return Result.success();
    }

    @Operation(summary = "切换套餐（降级保护见步骤23/24）")
    @AuditLog(module = "套餐", value = "切换套餐", type = OperationType.UPDATE)
    @PutMapping("/v1/plan/change")
    public Result<Void> changePlan(@Valid @RequestBody PlanSubscribeDTO dto) {
        planService.changePlan(dto);
        return Result.success();
    }
}
