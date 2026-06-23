package com.kunlun.base;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * kunlun-base 启动类 — SaaS 核心服务
 *
 * ⚠️ @MapperScan 只扫 base 模块的 mapper
 * ⚠️ @EnableFeignClients 扫 com.kunlun.base.feign → 启用跨服务调用（步骤22 调 auth 初始化管理员）
 * ⚠️ 不需要 @ComponentScan → 共享库的 Bean 通过 AutoConfiguration.imports 自动发现
 */
@SpringBootApplication
@MapperScan("com.kunlun.base.mapper")
@EnableFeignClients(basePackages = "com.kunlun.base.feign")
public class KunlunBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(KunlunBaseApplication.class, args);
    }
}
