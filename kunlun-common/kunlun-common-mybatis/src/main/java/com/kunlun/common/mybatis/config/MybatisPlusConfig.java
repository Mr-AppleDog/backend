package com.kunlun.common.mybatis.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 全局配置 — 拦截器链
 *
 * ⚠️ 拦截器顺序极其重要！
 *   MybatisPlusInterceptor 是一个"插件容器"
 *   innerInterceptor 按添加顺序依次执行 → 顺序错了结果就错
 *
 *   正确顺序：
 *     1. TenantLineInnerInterceptor（租户拦截器）
 *        → 先过滤数据范围 → WHERE tenant_id = 100 → 只看本租户数据
 *     2. PaginationInnerInterceptor（分页插件）
 *        → 再对已过滤的数据分页 → LIMIT 0, 10
 *
 *   错误顺序（如果分页在前）：
 *     先分页 → LIMIT 0, 10 → 拿到前10条（可能是其他租户的数据）
 *     再租户过滤 → WHERE tenant_id = 100 → 这10条可能都不是本租户的
 *     → 结果：0条数据 → 逻辑错误
 *
 *   规则：先缩小范围 → 再分页 → 数据正确
 *         先分页 → 再缩小范围 → 数据可能为空
 */
@RequiredArgsConstructor
@Configuration
public class MybatisPlusConfig {

    /** 租户拦截器Handler — @Component自动注入 */
    private final TenantLineHandlerImpl tenantLineHandlerImpl;

    /**
     * MyBatis-Plus 拦截器 — 统一管理所有插件
     *
     * ⚠️ 顺序：租户 → 分页
     *   1. 租户拦截器 → 先过滤数据范围
     *   2. 分页插件   → 再对过滤后的数据分页
     *
     * 以后加更多拦截器时，也要注意顺序：
     *   租户 → 分页 → 乐观锁 → ...
     *   "范围缩小"类的拦截器放在前面
     *   "功能增强"类的拦截器放在后面
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        // 1. 租户拦截器 — SQL自动拼接 WHERE tenant_id = ?
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(tenantLineHandlerImpl));

        // 2. 分页插件 — 所有查询的 page() 方法都需要这个
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));

        return interceptor;
    }
}
