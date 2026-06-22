package com.kunlun.auth.filter;

import cn.hutool.core.util.StrUtil;
import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.SecurityContext;
import com.kunlun.common.security.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 认证过滤器 — 每个请求进来，解析 Token → 设置 SecurityContext
 *
 * 这就是 feign 文档里说的"接收端"：
 *   前端请求带 Authorization: Bearer xxx
 *   → 过滤器解析 Token → SecurityContext.set(...)
 *   → 后续业务代码 / 租户拦截器 / 审计切面 都能从 SecurityContext 取到当前用户
 *   → 请求结束 → SecurityContext.clear()（防线程复用泄漏）
 *
 * OncePerRequestFilter → Spring 提供，保证每个请求只过滤一次（防转发重复执行）
 *
 * @Component → Spring Boot 自动注册为 Servlet Filter（无需手动配 FilterRegistrationBean）
 */
@Component
@RequiredArgsConstructor
public class AuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    /**
     * 白名单 — 不需要 Token 就能访问的路径
     *   注册/登录本身没 Token → 放行
     *   Knife4j 文档/静态资源 → 放行（不然文档打不开）
     */
    private static final List<String> WHITE_LIST = List.of(
            "/auth/login",
            "/auth/register",
            "/doc.html",
            "/swagger-ui",
            "/v3/api-docs",
            "/webjars",
            "/favicon.ico"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();

        try {
            // 1. 白名单 → 直接放行（不解析 Token）
            if (isWhitelisted(uri)) {
                filterChain.doFilter(request, response);
                return;
            }

            // 2. 解析 Authorization 头：Bearer xxx
            String authHeader = request.getHeader(SecurityConstant.HEADER_AUTHORIZATION);
            if (StrUtil.isNotBlank(authHeader) && authHeader.startsWith(SecurityConstant.TOKEN_PREFIX)) {
                // 截掉 "Bearer " 前缀，拿到 Token
                String token = authHeader.substring(SecurityConstant.TOKEN_PREFIX_LENGTH);
                // 解析 Token → 设置 SecurityContext（JwtUtil 内部处理，失败抛异常）
                jwtUtil.setContextFromToken(token);
            }
            // ⚠️ 没 Token 也不拦 → 业务代码用 BizAssert/SecurityContext 判断（如查用户为null则报未登录）
            //    这里只负责"有的话就解析"，不做强制鉴权（鉴权策略将来细化）

            filterChain.doFilter(request, response);
        } finally {
            // 3. 无论成功失败，请求结束清除线程上下文（防线程池复用泄漏）
            SecurityContext.clear();
        }
    }

    /**
     * 判断 URI 是否在白名单（前缀匹配）
     */
    private boolean isWhitelisted(String uri) {
        for (String prefix : WHITE_LIST) {
            if (uri.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
