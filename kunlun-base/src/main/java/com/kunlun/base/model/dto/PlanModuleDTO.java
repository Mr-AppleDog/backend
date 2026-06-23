package com.kunlun.base.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 套餐-模块矩阵项 DTO — 分配模块给套餐时用
 * planId 由接口路径传入，DTO 不含 planId
 */
@Data
public class PlanModuleDTO {

    @NotBlank(message = "模块编码不能为空")
    @Size(max = 50, message = "模块编码最长50字符")
    private String moduleCode;

    @Size(max = 100, message = "模块名称最长100字符")
    private String moduleName;

    /** 是否包含 — 1包含 0不包含（默认1） */
    private Integer enabled;
}
