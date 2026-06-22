package com.kunlun.auth.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS 跨域配置 — 允许前端开发服务器（localhost:3006等）调用后端API
 *
 * ⚠️ 使用 allowedOriginPatterns 而不是 allowedOrigins("*")：
 *   当 allowCredentials=true 时，allowedOrigins 不能设为 "*"（Spring 不允许）
 *   → 用 allowedOriginPatterns("http://localhost:*") → 安全 + 允许本地开发
 *
 * ⚠️ exposedHeaders 包含 Authorization 和 X-User-Id：
 *   前端可能需要从响应头读取这些字段 → 默认浏览器不暴露 → 需声明
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("http://localhost:*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Authorization", "X-User-Id")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
