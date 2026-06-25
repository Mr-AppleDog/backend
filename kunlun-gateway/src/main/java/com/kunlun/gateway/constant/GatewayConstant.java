package com.kunlun.gateway.constant;

/**
 * 网关常量 — header 名 / token 前缀 / JWT claim 名 / 鉴权白名单 / 网关层错误码
 *
 * ⚠️ 为什么网关自己定义常量，不复用 common-security 的 SecurityConstant？
 *   common-security 是 Servlet 体系（依赖 spring-boot-starter-web/security），
 *   网关基于 WebFlux 不能依赖它（详见 网关模块-kunlun-gateway.md §3.1）。遵循规则5「常量跟着模块走」，网关自带常量。
 *
 * ⚠️ 【线上协议】header 名 / claim 名必须与下游逐字节相同，否则下游读不到：
 *   HEADER_*  对齐 common-security.SecurityConstant（X-User-Id/X-User-Name）
 *             对齐 common-mybatis.MybatisConstant（X-Tenant-Id）
 *   CLAIM_*   对齐 common-security.SecurityConstant（userId/userName/tenantId）
 */
public final class GatewayConstant {

    private GatewayConstant() {
    }

    // ===== HTTP Header（与下游逐字节对齐）=====
    public static final String HEADER_AUTHORIZATION = "Authorization"; // ← 对齐 SecurityConstant
    public static final String HEADER_USER_ID       = "X-User-Id";     // ← 对齐 SecurityConstant
    public static final String HEADER_USER_NAME     = "X-User-Name";   // ← 对齐 SecurityConstant
    public static final String HEADER_TENANT_ID     = "X-Tenant-Id";   // ← 对齐 MybatisConstant
    public static final String TOKEN_PREFIX         = "Bearer ";       // ← 对齐 SecurityConstant

    // ===== JWT Claim（签发方 auth 写这些 key，网关按这些 key 读）=====
    public static final String CLAIM_USER_ID   = "userId";
    public static final String CLAIM_USER_NAME = "userName";
    public static final String CLAIM_TENANT_ID = "tenantId";

    // ===== 鉴权白名单（网关入口路径，含模块前缀；网关在 StripPrefix 前匹配）=====
    // ⚠️ 下游 SecurityConfig permitAll 是「剥离前缀后」的 /v1/...；网关白名单是「剥离前」的 /模块/v1/...，二者要对应
    public static final String[] WHITELIST = {
        "/auth/v1/auth/login",               // 登录（公开）
        "/auth/v1/auth/platform/login",      // 平台登录（公开）
        "/auth/v1/auth/register",            // 注册（公开）
        "/base/v1/tenants/register"          // 租户自助注册（公开）
    };

    // ===== 网关层错误码（镜像 Result 的 JSON 结构，不依赖 common-core）=====
    public static final int    CODE_UNAUTHORIZED = 401;
    public static final String MSG_UNAUTHORIZED   = "未登录或token无效";
    public static final int    CODE_FORBIDDEN     = 403;
    public static final String MSG_RPC_FORBIDDEN  = "RPC 接口不对外暴露";

    /** RPC 路径前缀（仅服务间 Feign 直连不经网关，外部打过来直接 403） */
    public static final String RPC_PATH_PREFIX = "/rpc/v1/";
}
