package com.kunlun.base.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 套餐更新 DTO — planCode 不可改（全局唯一标识）
 */
@Data
public class PlanUpdateDTO {

    @NotNull(message = "套餐ID不能为空")
    private Long id;

    private String planName;
    private Integer planType;
    private Integer status;
    private BigDecimal price;
    private Integer durationDays;
    private Integer maxUsers;
    private Integer maxStorageMb;
    private Integer sort;
    private String description;
}
