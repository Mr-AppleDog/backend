package com.kunlun.auth.enums;

import com.kunlun.common.core.response.IErrorCode;

/**
 * 认证模块错误码 — 1000-1099 段（CLAUDE.md 错误码分配）
 *
 * implements IErrorCode → 可被 Result.fail / BizAssert / BaseException 接受
 *   （和通用 ResultCode 一样接入统一异常体系）
 *
 * ⚠️ 规则3（零魔法值）：业务里所有认证相关错误都用这里的枚举，禁止裸字符串
 *
 * 1001-1007：用户/登录/Token/锁定 相关（步骤14定义 + 步骤18新增）
 * 1030-1099：角色/菜单/权限 相关（步骤16新增）
 */
public enum AuthErrorCode implements IErrorCode {

    // ===== 用户/登录/Token/锁定 错误码 1001-1007 =====
    USER_NOT_FOUND(1001, "用户不存在"),
    USERNAME_EXISTS(1002, "用户名已存在"),
    USERNAME_OR_PASSWORD_WRONG(1003, "用户名或密码错误"),
    ACCOUNT_DISABLED(1004, "账号已禁用"),
    TOKEN_INVALID(1005, "Token 无效或已过期"),
    UNAUTHORIZED(1006, "未登录或登录已失效"),
    ACCOUNT_LOCKED(1007, "账号已锁定，请30分钟后重试"),

    // ===== 角色 错误码 1030-1039 =====
    ROLE_NOT_FOUND(1030, "角色不存在"),
    ROLE_CODE_EXISTS(1031, "角色编码已存在"),
    ROLE_DISABLED(1032, "角色已禁用"),

    // ===== 菜单/权限 错误码 1040-1049 =====
    MENU_NOT_FOUND(1040, "菜单不存在"),
    MENU_CODE_EXISTS(1041, "菜单编码已存在"),
    MENU_PARENT_NOT_FOUND(1042, "父菜单不存在"),
    PERMISSION_DENIED(1043, "无操作权限"),

    // ===== 用户-角色/角色-菜单关联 错误码 1050-1059 =====
    USER_ROLE_EXISTS(1050, "用户已拥有该角色"),
    ROLE_MENU_EXISTS(1051, "角色已拥有该菜单权限"),

    // ===== 三 realm 权限段 1060-1069（G 阶段新增）=====
    REALM_REQUIRED(1060, "登录需指定用户域"),
    REALM_MISMATCH(1061, "用户域与接口要求不匹配"),
    PLATFORM_REQUIRED(1062, "该操作仅限平台用户"),
    TENANT_REQUIRED(1063, "该操作仅限租户用户"),
    TENANT_CODE_REQUIRED(1064, "租户用户登录需提供租户标识"),

    // ===== account 登录段 1065-1066（hotfix08 新增：account 全局唯一登录模型）=====
    ACCOUNT_REQUIRED(1065, "手机号或邮箱至少填写一个"),
    ACCOUNT_EXISTS(1066, "该手机号或邮箱已被注册"),

    ;

    private final int code;
    private final String msg;

    AuthErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMsg() {
        return msg;
    }
}
