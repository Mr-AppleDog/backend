package com.kunlun.auth;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 认证服务启动类
 *
 * @SpringBootApplication → 开启 Spring Boot 自动配置 + 组件扫描
 *   默认扫描范围：启动类所在包及子包（com.kunlun.auth.**）
 *   → controller / service / filter 等都在 com.kunlun.auth 下 → 会被扫描到
 *
 * @MapperScan → 扫描 Mapper 接口（com.kunlun.auth.mapper 包下的）
 *              → 不加这个，MyBatis-Plus 找不到 Mapper
 *
 * ⚠️ 共享库的 Bean 怎么被发现？
 *   每个 kunlun-common-* 模块都有 AutoConfiguration.imports 文件
 *   → Spring Boot 启动时自动读取 → 注册共享库的 @Configuration/@Component
 *   → 不需要手动 @ComponentScan（比显式扫描更优雅，符合 Spring Boot Starter 规范）
 */
@SpringBootApplication
@MapperScan("com.kunlun.auth.mapper")
public class KunlunAuthApplication {

    public static void main(String[] args) {
        SpringApplication.run(KunlunAuthApplication.class, args);
    }
}
