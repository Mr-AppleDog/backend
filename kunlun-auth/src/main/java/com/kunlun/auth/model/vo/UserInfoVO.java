package com.kunlun.auth.model.vo;

import lombok.Data;

import java.util.List;

/**
 * 用户信息 VO — 包含角色和权限标识列表
 *
 * 前端拿到这个 VO 后：
 *   roles → 渲染菜单（不同角色看不同菜单）
 *   permissions → 显示/隐藏按钮（不同权限看不同按钮）
 *   userId / userName / tenantId → 展示用户信息
 */
@Data
public class UserInfoVO {

    /** 用户ID */
    private Long userId;

    /** 用户姓名 */
    private String userName;

    /** 租户ID */
    private Long tenantId;

    /** 登录名 */
    private String loginName;

    /** 角色编码列表 — 如 ["ADMIN", "TEACHER"] */
    private List<String> roles;

    /** 权限标识列表 — 如 ["sys:user:add", "sys:user:edit"] */
    private List<String> permissions;
}
