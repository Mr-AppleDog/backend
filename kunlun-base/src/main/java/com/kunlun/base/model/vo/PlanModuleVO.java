package com.kunlun.base.model.vo;

import lombok.Data;

@Data
public class PlanModuleVO {
    private Long id;
    private Long planId;
    private String moduleCode;
    private String moduleName;
    private Integer enabled;
}
