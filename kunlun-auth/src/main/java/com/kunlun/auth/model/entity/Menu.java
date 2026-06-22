package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.TreeEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 菜单/权限实体 — extends TreeEntity（自动拥有 parentId/ancestors/sort + BaseEntity全字段）
 *
 * TreeEntity 提供：parentId/ancestors/sort
 * BaseEntity 提供：id/tenantId/createBy/createByName/createTime/updateBy/updateByName/updateTime/isDeleted
 * Menu 自有：menuName/menuCode/menuType/path/component/icon/visible/status/permission
 *
 * ⚠️ Menu 是树形结构 → extends TreeEntity → 不是 BaseEntity
 *   → 有 parentId/ancestors → 前端渲染菜单树时需要父子关系
 *
 * ⚠️ Menu 同时承担"菜单"和"权限"两个职责：
 *   type=0 目录 → 前端渲染分组
 *   type=1 菜单 → 前端渲染页面路由
 *   type=2 按钮 → 权限标识 → AuthFilter 权限检查用
 *
 * ⚠️ permission 字段是权限标识 → AuthFilter 用来判断"当前用户是否有此权限"
 *   如：sys:user:add → 表示"新增用户"权限
 *   → 只有 type=2(按钮) 才有 permission → 目录和菜单没有
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu")
public class Menu extends TreeEntity {

    /** 菜单/权限名称 */
    private String menuName;

    /** 菜单/权限编码 — 租户内唯一（如：sys:user:list） */
    private String menuCode;

    /** 类型：0目录 1菜单 2按钮 */
    private Integer menuType;

    /** 路由路径 — type=1菜单才需要（如 /system/user） */
    private String path;

    /** 前端组件路径 — type=1菜单才需要（如 system/user/index） */
    private String component;

    /** 图标 */
    private String icon;

    /** 是否可见：0隐藏 1显示 */
    private Integer visible;

    /** 状态：0正常 1禁用 */
    private Integer status;

    /** 权限标识 — type=2按钮才需要（如 sys:user:add） */
    private String permission;
}
