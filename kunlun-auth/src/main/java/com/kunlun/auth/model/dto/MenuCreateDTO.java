package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 菜单/权限创建入参 — 加校验注解
 *
 * ⚠️ parentId 默认 0 → 顶级目录 → 用 @NotNull 保证不为 null（Long 类型用 @NotNull）
 * ⚠️ menuType 必须传 → 0=目录 1=菜单 2=按钮 → 用 @NotNull 保证
 */
@Data
public class MenuCreateDTO {

    /** 父节点ID — 0=顶级，其他值=子菜单 */
    @NotNull(message = "父节点ID不能为null")
    private Long parentId;

    /** 菜单/权限名称 — 不能为空 */
    @NotBlank(message = "菜单名称不能为空")
    @Size(max = 50, message = "菜单名称最多50字符")
    private String menuName;

    /** 菜单/权限编码 — 不能为空 */
    @NotBlank(message = "菜单编码不能为空")
    @Size(max = 100, message = "菜单编码最多100字符")
    private String menuCode;

    /** 类型：0目录 1菜单 2按钮 — 必须传 */
    @NotNull(message = "菜单类型不能为null")
    private Integer menuType;

    /** 路由路径 — type=1菜单才需要，可选 */
    private String path;

    /** 前端组件路径 — type=1菜单才需要，可选 */
    private String component;

    /** 图标 — 可选 */
    private String icon;

    /** 是否可见：0隐藏 1显示 — 可选，默认1 */
    private Integer visible;

    /** 排序号 — 数字越小越靠前 */
    private Integer sort;

    /** 权限标识 — type=2按钮才需要，可选 */
    private String permission;
}
