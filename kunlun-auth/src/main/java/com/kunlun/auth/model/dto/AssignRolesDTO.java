package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 给用户分配角色入参（批量、全量覆盖式）
 *
 * ⚠️ 全量覆盖语义：传什么 roleIds，该用户最终就拥有这些角色（先清旧再建新）
 *    → 前端穿梭框「右栏」即最终角色集合，提交整个数组
 *    → roleIds 传空列表 = 解除该用户所有角色
 */
@Data
public class AssignRolesDTO {

    /** 角色ID列表（空列表表示解除全部角色） */
    @NotNull(message = "roleIds不能为null")
    private List<Long> roleIds;
}
