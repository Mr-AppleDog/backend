package com.kunlun.common.security.context;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 用户域 — 三 realm：平台 / 租户 / C 端
 *
 * 对齐「多租户应用市场架构设计」§2 三 realm 用户模型。
 *   PLATFORM  平台用户（sys_user，无 tenant_id 列，跨租户）— 本阶段 Admin(tenant_id=0) 临时归此域
 *   TENANT    租户用户（tenant_user，限本租户）
 *   USER      C 端用户（c_user，限本人）— Phase 7 落地
 *
 * value() → token realm 字符串值（JWT claim + 权限码前缀）：platform / tenant / user
 *
 * 归属 common-security 的 context 包（与 LoginUser/SecurityUtils 同包）：
 *   realm 是认证域概念，auth/base 都要用。
 */
public enum Realm {
    PLATFORM,   // 平台用户（sys_user，无 tenant_id，跨租户）
    TENANT,     // 租户用户（tenant_user，限本租户）
    USER;       // C 端用户（c_user，限本人）

    /**
     * token realm 字符串值（JWT claim + 权限码前缀）
     *
     * ⚠️ G 阶段加 @JsonValue：Jackson 序列化 Realm 输出小写 value()（platform/tenant/user），
     *   与 JwtUtil 存 token 的小写 realm 一致（LoginVO.realm 不再序列化成大写 PLATFORM）。
     *   前端 setRealm 已 toUpperCase 容错，统一后端侧避免依赖前端容错。
     *   反序列化不涉及（LoginVO.realm 是后端→前端输出，无 realm 入参）。
     */
    @JsonValue
    public String value() {
        return name().toLowerCase();   // platform / tenant / user
    }
}
