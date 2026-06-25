package com.kunlun.auth.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.security.filter.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

/**
 * Spring Security 配置 — 替换原手写 AuthFilter
 *
 * ⚠️ 白名单（permitAll）：/v1/auth/login, /v1/auth/register, /internal/**, swagger
 *   → 原 AuthFilter.WHITE_LIST 迁移到这里
 * ⚠️ 权限：本步先到 authenticated（登录即可），方法级 @PreAuthorize 后续逐步标注
 * ⚠️ 无状态（STATELESS）：JWT 不用 session
 * ⚠️ 未认证/无权限 → 返回 JSON Result（非 Spring 默认 HTML）
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // 开启 @PreAuthorize
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();   // 替换 hutool BCrypt
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())                    // JWT 无状态，关 CSRF
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // 白名单（原 AuthFilter.WHITE_LIST）
                .requestMatchers(
                    "/v1/auth/login",
                    "/v1/auth/platform/login",
                    "/v1/auth/register",
                    "/rpc/v1/**",           // RPC 内部接口（Feign 服务间，网关拒外部）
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
                        writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, AuthErrorCode.UNAUTHORIZED))
                .accessDeniedHandler((request, response, accessDeniedException) ->
                        writeJson(response, HttpServletResponse.SC_FORBIDDEN, AuthErrorCode.PERMISSION_DENIED))
            )
            // JWT 过滤器加在 UsernamePasswordAuthenticationFilter 前
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private void writeJson(HttpServletResponse response, int status, AuthErrorCode errorCode) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(errorCode)));
    }
}
