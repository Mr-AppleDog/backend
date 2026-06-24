package com.kunlun.base.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.core.response.ResultCode;
import com.kunlun.common.security.filter.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

/**
 * base 服务的 Spring Security 配置 — 步骤22 新增
 *
 * ⚠️ 为什么必须有（见文档 1.4）：
 *   安全迁移让 common-security 带了 spring-boot-starter-security → base classpath 有了 Spring Security
 *   但 base 之前没有 SecurityConfig → Spring Boot 默认安全配置把所有接口锁成 401
 *   → 本步补这个 Bean，让 base 走"JWT 无状态 + 白名单 + 其余登录"和 auth 一致
 *
 * ⚠️ base 不做登录（登录在 auth）→ 不需要 UserDetailsService / AuthenticationManager / PasswordEncoder
 *   只需要：解析 JWT → 设 SecurityContextHolder → 套餐接口能取到当前租户（SecurityUtils.getTenantId）
 *
 * ⚠️ 白名单（permitAll）：
 *   /v1/tenant/register  ← 租户自助注册（公开，未登录）
 *   /internal/**          ← 预留：将来 base 若暴露 RPC 接口（本步 base 是 Feign 调用方，不暴露）
 *   swagger 系列
 *   其余 authenticated（登录即可，方法级 @PreAuthorize 后续补）
 *
 * ⚠️ 401/403 用 ResultCode.UNAUTHORIZED/FORBIDDEN（core 模块，base 依赖得到；不用 auth 的 AuthErrorCode）
 * ⚠️ 未认证/无权限 → 返回 JSON Result（非 Spring 默认 HTML），和 auth 一致
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // 三 realm 地基：开启 @PreAuthorize（base 接口打权限码前置）
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())                    // JWT 无状态，关 CSRF
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // 白名单
                .requestMatchers(
                    "/v1/tenants/register",     // 租户自助注册（公开）
                    "/rpc/v1/**",               // RPC 内部接口（预留放行，网关拒外部）
                    "/doc.html",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/webjars/**",
                    "/favicon.ico"
                ).permitAll()
                .anyRequest().authenticated()               // 其余需登录
            )
            // 未认证 → 401 JSON；无权限 → 403 JSON
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint((request, response, authException) ->
                        writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, ResultCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, accessDeniedException) ->
                        writeJson(response, HttpServletResponse.SC_FORBIDDEN, ResultCode.FORBIDDEN))
            )
            // JWT 过滤器加在 UsernamePasswordAuthenticationFilter 前
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private void writeJson(HttpServletResponse response, int status, ResultCode errorCode) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(errorCode)));
    }
}
