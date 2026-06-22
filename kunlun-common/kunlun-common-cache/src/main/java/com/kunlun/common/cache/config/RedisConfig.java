package com.kunlun.common.cache.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 配置 — 定义 RedisTemplate&lt;String, Object&gt; 的序列化方式
 *
 * ⚠️ 为什么要自定义 RedisTemplate？
 *   Spring Boot 默认注入的 RedisTemplate 用 JDK 原生序列化（ObjectOutputStream）
 *   → 存进 Redis 的是二进制乱码 → Redis 客户端（RDM/命令行）看不懂 → 难调试
 *   → 反序列化必须类完全一致 → 跨模块容易出错
 *
 *   自定义后：
 *     key   用 StringRedisSerializer → 存的是普通字符串（user:1）→ 可读
 *     value 用 JSON 序列化           → 存的是 JSON → 可读、跨语言、易调试
 *
 * ⚠️ 为什么用 GenericJackson2JsonRedisSerializer？
 *   它会带上类型信息（@class 字段） → 反序列化时能还原成原始类型
 *   → 存 User 对象 → 取出来还是 User，不是 LinkedHashMap
 *   → 内部自带默认 ObjectMapper → 不用自己配 Jackson
 *
 * ⚠️ 为什么 value 是 Object 而不是具体类型？
 *   缓存存的数据类型不固定（有时存 User、有时存 List、有时存 String）
 *   → 用 Object 接住所有类型 → 一个 RedisTemplate 通吃
 *   → 取出时调用方自己强转（如 User u = (User) redisUtil.get(key)）
 */
@Configuration
public class RedisConfig {

    /**
     * 自定义 RedisTemplate — 覆盖默认的 JDK 序列化
     *
     * @param factory Redis 连接工厂（Spring Boot 根据 application.yml 的 spring.redis 自动创建）
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        // 序列化器
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer jsonSerializer = new GenericJackson2JsonRedisSerializer();

        // key & hashKey → String（可读）
        template.setKeySerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);

        // value & hashValue → JSON（可读 + 带类型）
        template.setValueSerializer(jsonSerializer);
        template.setHashValueSerializer(jsonSerializer);

        // ⚠️ 必须调用：让上面的序列化器配置生效
        template.afterPropertiesSet();
        return template;
    }
}
