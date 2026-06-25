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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 套餐管理接口 — 平台管理员专用
 *
 * ⚠️ sys_plan / sys_plan_module 是平台级表 → 不受租户隔离
 *
 * ⚠️ API 规范：资源复数 plans；写入统一 POST；更新 /update、删除 /delete、分配 /assign-modules 结尾
 * ⚠️ 三 realm 地基：
 *   平台域（platform:plan:*）→ 套餐定义/矩阵管理，仅平台超管
 *   租户域（tenant:plan:subscribe/change）→ 租户选购/切换套餐
 */
@Tag(name = "套餐管理", description = "套餐定义 + 功能矩阵（应用市场数据基础）")
@RestController
@RequiredArgsConstructor
public class PlanController {

    private final PlanService planService;

    @Operation(summary = "创建套餐")
    @PreAuthorize("@perm.has('platform:plan:create')")
    @AuditLog(module = "套餐", value = "创建套餐", type = OperationType.INSERT)
    @PostMapping("/v1/plans")
    public Result<Long> createPlan(@Valid @RequestBody PlanCreateDTO dto) {
        return Result.success(planService.createPlan(dto));
    }

    @Operation(summary = "更新套餐")
    @PreAuthorize("@perm.has('platform:plan:update')")
    @AuditLog(module = "套餐", value = "更新套餐", type = OperationType.UPDATE)
    @PostMapping("/v1/plans/{id}/update")
    public Result<Void> updatePlan(@PathVariable Long id, @Valid @RequestBody PlanUpdateDTO dto) {
        dto.setId(id);   // 路径 id 设进 DTO（规范10）
        planService.updatePlan(dto);
        return Result.success();
    }

    @Operation(summary = "删除套餐（套餐下无租户才可删）")
    @PreAuthorize("@perm.has('platform:plan:delete')")
    @AuditLog(module = "套餐", value = "删除套餐", type = OperationType.DELETE)
    @PostMapping("/v1/plans/{id}/delete")
    public Result<Void> deletePlan(@PathVariable Long id) {
        planService.deletePlan(id);
        return Result.success();
    }

    @Operation(summary = "套餐详情（含模块矩阵）")
    @PreAuthorize("@perm.has('platform:plan:read')")
    @GetMapping("/v1/plans/{id}")
    public Result<PlanVO> getPlan(@PathVariable Long id) {
        return Result.success(planService.getPlanDetail(id));
    }

    @Operation(summary = "分页查询套餐列表")
    @PreAuthorize("@perm.hasAny('platform:plan:list', 'tenant:plan:list')")
    @GetMapping("/v1/plans/list")
    public Result<PageResult<PlanVO>> listPlans(PlanCriteria criteria,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(planService.listPlans(criteria, pageNum, pageSize));
    }

    @Operation(summary = "给套餐分配模块（功能矩阵全量替换）")
    @PreAuthorize("@perm.has('platform:plan:assign')")
    @AuditLog(module = "套餐", value = "分配模块", type = OperationType.UPDATE)
    @PostMapping("/v1/plans/{id}/assign-modules")
    public Result<Void> assignModules(@PathVariable Long id, @Valid @RequestBody List<PlanModuleDTO> modules) {
        planService.getPlanDetail(id); // 校验套餐存在
        planService.assignModules(id, modules);
        return Result.success();
    }

    @Operation(summary = "绑定套餐（首次选购）")
    @PreAuthorize("@perm.has('tenant:plan:subscribe')")
    @AuditLog(module = "套餐", value = "绑定套餐", type = OperationType.UPDATE)
    @PostMapping("/v1/plans/subscribe")
    public Result<Void> subscribePlan(@Valid @RequestBody PlanSubscribeDTO dto) {
        planService.subscribePlan(dto);
        return Result.success();
    }

    @Operation(summary = "切换套餐（降级保护见步骤23/24）")
    @PreAuthorize("@perm.has('tenant:plan:change')")
    @AuditLog(module = "套餐", value = "切换套餐", type = OperationType.UPDATE)
    @PostMapping("/v1/plans/change")
    public Result<Void> changePlan(@Valid @RequestBody PlanSubscribeDTO dto) {
        planService.changePlan(dto);
        return Result.success();
    }
}
