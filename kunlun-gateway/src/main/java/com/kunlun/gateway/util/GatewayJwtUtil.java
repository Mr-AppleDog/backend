package com.kunlun.gateway.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * 网关层 JWT 解析工具 — 只做「解析 + 验签」，不做签发（签发在 kunlun-auth）
 *
 * ⚠️ 为什么不复用 common-security.JwtUtil？
 *   同 GatewayConstant/GatewayResponse 的理由：common-security 是 Servlet 体系，
 *   网关是 Reactive，不能依赖（详见 网关模块-kunlun-gateway.md §3.1）。本类用 jjwt 直接解析，
 *   逻辑与 JwtUtil.parseToken 等价。
 *
 * ⚠️ jwt.secret 必须与 kunlun-auth / kunlun-base 完全相同：
 *   签发方（auth）和校验方（网关）共用同一把 HMAC 密钥才能验签通过。
 *   三个 application.yml 的 jwt.secret 逐字符一致。
 */
//todo 我觉网关模块的jWTUTil 和 Gateway Response有些冗余
@Component
public class GatewayJwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    /**
     * 解析并验签 token
     *
     * @param token JWT 字符串（不含 "Bearer " 前缀）
     * @return Claims（含 userId / userName / tenantId）
     * @throws io.jsonwebtoken.JwtException token 非法 / 签名错误 / 已过期
     *                                       → 由 AuthGlobalFilter 捕获转 401
     */
    public Claims parse(String token) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser()
                .verifyWith(key)                  // 设置验签密钥
                .build()                          // 构建解析器
                .parseSignedClaims(token)         // 解析 + 验签（失败抛 JwtException）
                .getPayload();                     // 取 Payload（Claims）
    }
}
