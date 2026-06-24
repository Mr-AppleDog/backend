package com.kunlun.common.security.util;

import cn.hutool.core.util.ObjectUtil;
import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/**
 * JWT工具类 — Token签发 / 解析 / 验证
 *
 * 作用：
 *   1. kunlun-auth 登录时 → JwtUtil.generateToken() → 签发Token给前端
 *   2. 网关/认证过滤器 → JwtUtil.parseToken() → 解析Token获取用户信息
 *   3. 解析后存到 SecurityContext → 业务代码随时取
 *
 * 为什么JwtUtil是Spring @Component而不是纯工具类？
 *   JWT密钥和过期时间来自 application.yml 配置 → 需要 @Value 注入
 *   @Component + @Value → 各服务只需在yml里配置密钥和过期时间即可
 *   不需要每个服务自己管理密钥 → 简单
 *
 * ⚠️ JWT Token 结构（3段）：
 *   Header：   { "alg": "HS256", "typ": "JWT" }
 *   Payload：  { "sub": "1", "userId": 1, "userName": "张三", "tenantId": 100, "realm": "tenant", "userType": "tenant_admin", "permissions": [...], "iat": ..., "exp": ... }
 *   Signature： HMACSHA256(base64(header) + "." + base64(payload), secretKey)
 *
 * ⚠️ jjwt 0.12.x API 变化（和旧版不同）：
 *   旧版：Jwts.parser().setSigningKey(secret).parseClaimsJws(token)
 *   新版：Jwts.parser().verifyWith(key).build().parseSignedClaims(token)
 *   旧版：Jwts.builder().signWith(SignatureAlgorithm.HS256, secret)
 *   新版：Jwts.builder().signWith(key, Jwts.SIG.HS256).compact()
 *   → 我们用的是新版API（jjwt 0.12.6）
 */
@Slf4j
@Component
public class JwtUtil {

    /** JWT密钥 — 从 application.yml 注入：jwt.secret */
    @Value("${" + SecurityConstant.JWT_SECRET_KEY + "}")
    private String secret;

    /** JWT过期时间（秒） — 从 application.yml 注入：jwt.expire-seconds */
    @Value("${" + SecurityConstant.JWT_EXPIRE_KEY + "}")
    private long expireSeconds;

    // ===== 签发Token =====

    /**
     * 签发JWT Token — 登录成功后调用
     *
     * 三 realm 地基：token 额外携带 realm/userType/permissions，
     *   使请求级 JwtAuthenticationFilter 重建的 LoginUser.permissions 非空 → @PreAuthorize("@perm.has") 直接生效，
     *   不再每请求查库加载权限。
     *
     * @param realm       用户域（platform/tenant/user）
     * @param userId      用户ID → 存入Token的claims
     * @param userName    用户姓名 → 存入Token的claims
     * @param tenantId    租户ID → 存入Token的claims（platform 域为 null/0）
     * @param userType    主角色码（super_admin 等，超管通配用）
     * @param permissions 权限码列表 → 存入Token的claims（请求级 @perm.has 用）
     * @return JWT Token字符串
     */
    public String generateToken(Realm realm, Long userId, String userName, Long tenantId,
                                String userType, List<String> permissions) {
        Date now = new Date();
        Date expireDate = new Date(now.getTime() + expireSeconds * 1000);

        SecretKey key = getKey();

        return Jwts.builder()
                .subject(String.valueOf(userId))                    // subject = userId（标准字段）
                .claim(SecurityConstant.CLAIM_USER_ID, userId)     // 自定义claims
                .claim(SecurityConstant.CLAIM_USER_NAME, userName)
                .claim(SecurityConstant.CLAIM_TENANT_ID, tenantId)
                .claim(SecurityConstant.CLAIM_REALM, ObjectUtil.isNull(realm) ? null : realm.value())
                .claim(SecurityConstant.CLAIM_USER_TYPE, userType)
                .claim(SecurityConstant.CLAIM_PERMISSIONS, permissions)
                .issuedAt(now)                                     // 签发时间
                .expiration(expireDate)                            // 过期时间
                .signWith(key, Jwts.SIG.HS256)                    // HMAC-SHA256签名
                .compact();                                        // 生成Token字符串
    }

    // ===== 解析Token =====

    /**
     * 解析JWT Token — 认证过滤器调用
     *
     * @param token JWT Token字符串
     * @return Claims对象（包含 userId / userName / tenantId）
     * @throws io.jsonwebtoken.ExpiredJwtException    Token已过期
     * @throws io.jsonwebtoken.MalformedJwtException  Token格式错误
     */
    public Claims parseToken(String token) {
        SecretKey key = getKey();

        return Jwts.parser()
                .verifyWith(key)                                    // 设置验证密钥
                .build()                                            // 构建解析器
                .parseSignedClaims(token)                           // 解析并验证签名
                .getPayload();                                      // 获取Payload（Claims）
    }

    // ===== 辅助方法 =====

    /**
     * 从Token解析出LoginUser（供JwtAuthenticationFilter构造认证信息）
     *
     * ⚠️ 改造点（Spring Security 迁移）：原 setContextFromToken 设自定义 SecurityContext
     *   → 现改为返回 LoginUser → 由 JwtAuthenticationFilter 设入 SecurityContextHolder
     *
     * ⚠️ 三 realm 地基：token 现携带 realm/userType/permissions，
     *   解析后 LoginUser.permissions 非空 → 请求级 @PreAuthorize("@perm.has") 直接生效，
     *   不再"permissions 留空、每请求查库"。
     *
     * @param token JWT Token字符串
     * @return LoginUser（含 userId/userName/tenantId + realm/userType/permissions）
     */
    @SuppressWarnings("unchecked")
    public LoginUser parseToLoginUser(String token) {
        Claims claims = parseToken(token);

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(claims.get(SecurityConstant.CLAIM_USER_ID, Long.class));
        loginUser.setRealName(claims.get(SecurityConstant.CLAIM_USER_NAME, String.class));
        loginUser.setTenantId(claims.get(SecurityConstant.CLAIM_TENANT_ID, Long.class));

        // 三 realm：解析域/主角色码/权限码 → 请求级 LoginUser.permissions 非空
        String realmStr = claims.get(SecurityConstant.CLAIM_REALM, String.class);
        if (ObjectUtil.isNotNull(realmStr)) {
            loginUser.setRealm(Realm.valueOf(realmStr.toUpperCase()));
        }
        loginUser.setUserType(claims.get(SecurityConstant.CLAIM_USER_TYPE, String.class));
        loginUser.setPermissions(claims.get(SecurityConstant.CLAIM_PERMISSIONS, List.class));

        log.debug("JWT解析成功: userId={}, userName={}, tenantId={}, realm={}, userType={}",
                loginUser.getUserId(), loginUser.getRealName(), loginUser.getTenantId(),
                loginUser.getRealm(), loginUser.getUserType());
        return loginUser;
    }

    /**
     * 生成HMAC-SHA密钥 — 从配置的secret字符串转换
     *
     * HMAC-SHA256密钥要求：至少256位（32字节）
     * secret字符串长度 ≥ 32 → 转成byte[] → 满足要求
     * secret字符串长度 < 32 → jjwt会报错 → 配置时注意长度
     *
     * @return SecretKey对象
     */
    private SecretKey getKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
