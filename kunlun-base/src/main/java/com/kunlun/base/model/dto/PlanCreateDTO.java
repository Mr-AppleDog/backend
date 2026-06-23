package com.kunlun.base.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 套餐创建 DTO — 平台管理员创建套餐
 */
@Data
public class PlanCreateDTO {

    @NotBlank(message = "套餐名称不能为空")
    @Size(max = 50, message = "套餐名称最长50字符")
    private String planName;

    /** 套餐编码 — 全局唯一，大写字母开头 */
    @NotBlank(message = "套餐编码不能为空")
    @Size(min = 2, max = 50, message = "套餐编码长度2-50字符")
    @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "套餐编码必须大写字母开头，只含大写字母/数字/下划线")
    private String planCode;

    /** 许可证类型 — 0试用 1标准 2高级（默认试用） */
    private Integer planType;

    /** 套餐价格（元） */
    private BigDecimal price;

    /** 套餐时长（天），0=永久 */
    private Integer durationDays;

    /** 用户配额 */
    private Integer maxUsers;

    /** 存储配额（MB） */
    private Integer maxStorageMb;

    /** 排序 */
    private Integer sort;

    /** 描述 */
    private String description;
}
