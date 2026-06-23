package com.kunlun.common.security.filter;

import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * JWT 认证过滤器 — 解析 token → LoginUser → SecurityContextHolder
 *
 * ⚠️ 替换原 AuthFilter 的 token 解析部分
 * ⚠️ 白名单/权限检查由 SecurityFilterChain 接管（本 filter 只管"解析+设上下文"）
 * ⚠️ permissions(authorities) 不从 token 取 → token 只存 userId/userName/tenantId
 *   → 登录时 UserDetailsService 已加载 permissions 进 LoginUser
 *   → 本 filter 请求时重建 LoginUser（permissions 为空）→ 需要方法级权限时再增强加载
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader(SecurityConstant.HEADER_AUTHORIZATION);

        if (authHeader != null && authHeader.startsWith(SecurityConstant.TOKEN_PREFIX)) {
            String token = authHeader.substring(SecurityConstant.TOKEN_PREFIX_LENGTH);
            try {
                LoginUser loginUser = jwtUtil.parseToLoginUser(token);

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (Exception e) {
                log.warn("JWT 解析失败: {}", e.getMessage());
                // 不设上下文 → 后续 SecurityFilterChain 按"未认证"处理 → 401
            }
        }

        filterChain.doFilter(request, response);
    }
}
