package com.kunlun.common.feign.config;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.SecurityContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.stereotype.Component;

/**
 * Feign 上下文拦截器 — 服务间调用时透传当前登录用户信息
 *
 * 为什么需要它？
 *   服务A（已登录）通过 Feign 调用服务B
 *   → 服务B 在另一个进程，拿不到服务A 的 SecurityContext（ThreadLocal 是进程内的）
 *   → 拦截器在 Feign 请求发出前，把 userId/userName/tenantId 塞进 HTTP Header
 *   → 服务B 收到请求，从 Header 解析，重建自己的 SecurityContext
 *   → 这就是"上下文穿透"（trace propagation）
 *
 * ⚠️ 这是"发送端"：
 *   只负责把上下文放进 Header 发出去
 *   接收端（服务B）从 Header 解析重建 SecurityContext → 属于认证过滤器的工作
 *   → 本步骤只做发送端，接收端将来在服务模块 / 扩展 security 时实现（渐进式）
 *
 * ⚠️ 为什么 @Component 就够了？
 *   Spring Cloud Feign 会自动扫描所有 RequestInterceptor Bean
 *   → 应用到所有 @FeignClient 发出的请求
 *   → 不用手动注册
 */
@Component
public class FeignContextInterceptor implements RequestInterceptor {

    /**
     * Feign 发请求前调用 — 在这里塞 Header
     *
     * @param template Feign 请求模板，可以往里加 Header
     */
    @Override
    public void apply(RequestTemplate template) {
        // 当前登录用户信息（可能为 null，如系统内部调用）
        Long userId = SecurityContext.getUserId();
        String userName = SecurityContext.getUserName();
        Long tenantId = SecurityContext.getTenantId();

        // 透传用户ID（非空才塞，避免塞 "null" 字符串）
        if (ObjectUtil.isNotNull(userId)) {
            template.header(SecurityConstant.HEADER_USER_ID, String.valueOf(userId));
        }

        // 透传用户姓名
        if (StrUtil.isNotBlank(userName)) {
            template.header(SecurityConstant.HEADER_USER_NAME, userName);
        }

        // 透传租户ID
        if (ObjectUtil.isNotNull(tenantId)) {
            template.header(MybatisConstant.HEADER_TENANT_ID, String.valueOf(tenantId));
        }
    }
}
