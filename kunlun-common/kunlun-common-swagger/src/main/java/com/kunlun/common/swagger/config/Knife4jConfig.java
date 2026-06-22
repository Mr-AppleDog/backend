package com.kunlun.common.swagger.config;

import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.swagger.constant.SwaggerConstant;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j / OpenAPI3 配置 — 定义文档元信息 + 全局 JWT 授权
 *
 * ⚠️ 为什么要定义全局授权（SecurityScheme）？
 *   调试接口时，需要带 Token（JWT）才能访问受保护接口
 *   → 在文档右上角"Authorize"输入一次 Token → 后续所有接口自动带上
 *   → 不用每个接口手动塞 Authorization Header
 *
 *   SecurityScheme 定义"怎么传 Token"：
 *     type   = HTTP       → 用 HTTP Authorization 传
 *     scheme = bearer     → Bearer 方案（Bearer + 空格 + Token）
 *     in     = HEADER     → 放在 HTTP Header 里
 *     name   = Authorization（来自 SecurityConstant，不是魔法值）
 *
 * ⚠️ OpenAPI 的类都来自 io.swagger.v3.oas.models（springdoc 提供，knife4j starter 间接带入）
 *
 * ⚠️ @Bean OpenAPI：
 *   SpringBoot 启动时扫描到这个 Bean → Knife4j 用它生成文档
 *   → 每个服务模块只要依赖了 swagger 模块 → 自动获得这套文档配置
 */
@Configuration
public class Knife4jConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                // 1. 文档元信息（标题/描述/版本/联系人）
                .info(new Info()
                        .title(SwaggerConstant.DOC_TITLE)
                        .description(SwaggerConstant.DOC_DESCRIPTION)
                        .version(SwaggerConstant.DOC_VERSION)
                        .contact(new Contact().name("昆仑团队")))
                // 2. 全局授权方案：定义"怎么传 Token"
                .components(new Components()
                        .addSecuritySchemes(SwaggerConstant.SECURITY_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")          // OpenAPI 规范值：Bearer 方案
                                        .bearerFormat("JWT")       // Token 格式标识
                                        .in(SecurityScheme.In.HEADER)
                                        .name(SecurityConstant.HEADER_AUTHORIZATION)))  // Header 名用常量
                // 3. 全局应用授权：所有接口默认带这个授权（可被单个接口覆盖）
                .addSecurityItem(new SecurityRequirement()
                        .addList(SwaggerConstant.SECURITY_SCHEME));
    }
}
