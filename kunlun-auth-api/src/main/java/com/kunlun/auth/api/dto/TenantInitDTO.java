package com.kunlun.auth.api.dto;

import lombok.Data;

import java.util.List;

/**
 * 租户初始化入参 — base 侧构造、auth 侧接收，字段定义唯一（放 kunlun-auth-api 共享）
 *
 * ⚠️ 这是跨服务契约 DTO（非前端入参）→ 不加 @Valid/@NotBlank 校验注解
 *   校验由 base 侧 registerTenant 对 TenantRegisterDTO 做（前端入参才校验）
 *   auth 侧收到的是 base 内部调用产生的，信任调用方
 *
 * ⚠️ username = 手机号（注册时"手机号即账号"，base 侧把 adminPhone 赋给 username）
 */
@Data
public class TenantInitDTO {

    /** 新租户ID — auth 侧据此给 user/role/menu 填 tenantId（显式 set，不依赖上下文） */
    private Long tenantId;

    /** 管理员账号 = 手机号（租户内唯一） */
    private String username;

    /** 管理员密码（明文，auth 侧 BCryptPasswordEncoder 加密） */
    private String password;

    /** 管理员姓名 */
    private String realName;

    /** 管理员手机号（与 username 同值） */
    private String phone;

    /** 管理员邮箱（可选） */
    private String email;

    /** 租户开通的模块编码列表 — 本步菜单全量复制，此字段暂记录供将来按模块过滤（步骤23 应用开通用） */
    private List<String> moduleCodes;
}
