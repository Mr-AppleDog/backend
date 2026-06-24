package com.kunlun.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 昆仑 API 网关启动类
 *
 * ⚠️ 网关是 WebFlux/Reactive 应用，靠 gateway starter 自动装配，无需任何额外注解：
 *   - 不需要 @MapperScan（网关不连数据库）
 *   - 不需要 @EnableFeignClients（网关不发起 Feign 调用，只做路由转发）
 *   - 不需要 @ComponentScan（默认扫启动类所在包 com.kunlun.gateway，覆盖 filter/util/model）
 */
@SpringBootApplication
public class KunlunGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(KunlunGatewayApplication.class, args);
    }
}
