package com.kunlun.base.model.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 套餐输出 VO — 详情查询时含 modules 列表（套餐包含哪些模块）
 */
@Data
public class PlanVO {

    private Long id;
    private String planName;
    private String planCode;
    private Integer planType;
    private Integer status;
    private BigDecimal price;
    private Integer durationDays;
    private Integer maxUsers;
    private Integer maxStorageMb;
    private Integer sort;
    private String description;
    private LocalDateTime createTime;

    /** 套餐包含的模块列表 — 详情查询时填充 */
    private List<PlanModuleVO> modules;
}
