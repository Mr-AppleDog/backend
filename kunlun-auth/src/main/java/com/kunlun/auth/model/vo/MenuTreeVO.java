package com.kunlun.auth.model.vo;

import lombok.Data;

import java.util.List;

/**
 * 菜单树节点 VO — 前端渲染菜单树用
 *
 * 和 Menu 实体的区别：
 *   Menu 实体 → 数据库映射 → 有审计字段（createBy/updateBy等）
 *   MenuTreeVO → 前端展示 → 只保留前端需要的字段 + children 子节点列表
 *   → 不把审计字段暴露给前端 → 数据安全
 */
@Data
public class MenuTreeVO {

    /** 菜单ID */
    private Long id;

    /** 父节点ID */
    private Long parentId;

    /** 菜单名称 */
    private String menuName;

    /** 菜单编码 */
    private String menuCode;

    /** 类型：0目录 1菜单 2按钮 */
    private Integer menuType;

    /** 路由路径 */
    private String path;

    /** 前端组件路径 */
    private String component;

    /** 图标 */
    private String icon;

    /** 排序号 */
    private Integer sort;

    /** 是否可见 */
    private Integer visible;

    /** 权限标识 */
    private String permission;

    /** 子节点列表 — 递归构建树时填充 */
    private List<MenuTreeVO> children;
}
