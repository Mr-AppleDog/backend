package com.kunlun.base.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 套餐绑定/切换入参 — 登录后操作（当前租户从 SecurityUtils 取，不传 tenantId）
 *
 * ⚠️ subscribe 与 change 共用此 DTO（都只传 planId）
 */
@Data
public class PlanSubscribeDTO {

    /** 套餐ID — 要绑定/切换到的套餐 */
    @NotNull(message = "套餐不能为空")
    private Long planId;
}
