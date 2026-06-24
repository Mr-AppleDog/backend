package com.kunlun.common.core.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 全局序列化配置 — Long → String
 *
 * ⚠️ 为什么：雪花ID（如 2069632769516601346）超过 JS Number.MAX_SAFE_INTEGER(9007199254740991)
 *    → 前端 JSON.parse 把大数字解析成 Number 时精度丢失（末尾被改）
 *    → 前端用丢精度的 ID 调接口 → 后端找不到 → "用户不存在"
 *    → 把 Long 序列化成 String，前端拿到字符串不丢精度
 *
 * ⚠️ 只影响序列化（响应）：Long → "2069632769516601346"（字符串）
 *    反序列化（请求）不受影响：前端传 "1" 或 1，Jackson 都能转成 Long
 *
 * ⚠️ 注册方式：靠 common-core 的 AutoConfiguration.imports（服务启动类在 com.kunlun.{module}，
 *    默认扫描不含 com.kunlun.common.*，共享 Bean 靠 imports 注册，同 GlobalExceptionHandler）
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLongToStringCustomizer() {
        return builder -> {
            // Long（包装类型，实体字段多为 Long）+ long（基本类型，如 PageResult.total）都转 String
            // ⚠️ 用 serializerByType 而非 builder.modules(module)：
            //   modules(module) 会替换 Spring Boot 自动注册的全部 modules（含 JavaTimeModule/jsr310）
            //   → LocalDateTime 无法序列化（User.createTime/updateTime 等）→ HttpMessageConversionException 501
            //   serializerByType 只追加 Long 序列化器，不动 modules，jsr310/jdk8 等默认全保留
            builder.serializerByType(Long.class, ToStringSerializer.instance);
            builder.serializerByType(Long.TYPE, ToStringSerializer.instance);
        };
    }
}
