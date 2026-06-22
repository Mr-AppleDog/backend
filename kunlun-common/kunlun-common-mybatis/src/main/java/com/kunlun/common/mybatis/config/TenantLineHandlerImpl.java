package com.kunlun.common.mybatis.config;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.security.context.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.stereotype.Component;

/**
 * 租户拦截器Handler — 告诉MyBatis-Plus当前租户ID是多少、哪些表要忽略
 *
 * TenantLineInnerInterceptor 是拦截器（修改SQL）
 * TenantLineHandler 是数据提供者（告诉拦截器：租户ID=?、租户字段名=?）
 *
 * 两者配合：
 *   TenantLineInnerInterceptor 改SQL → 需要知道租户ID → 调用Handler.getTenantId()
 *   Handler.getTenantId() → 从SecurityContext取 → 返回给拦截器
 *   拦截器拿到租户ID → 拼接 WHERE tenant_id = 100 → 执行
 *
 * ⚠️ 超级租户放行：
 *   当 SecurityContext.getTenantId() == SUPER_TENANT_ID(0L) 时
 *   → 代表平台管理员 → 不受租户隔离限制 → 能看所有数据
 *   → ignoreTable() 返回 true → 拦截器不拼接 WHERE → 放行
 *
 * ⚠️ 无租户上下文放行：
 *   当 SecurityContext.getTenantId() == null 时
 *   → 代表非登录场景（如系统初始化、定时任务等）
 *   → ignoreTable() 返回 true → 不拼接 WHERE → 放行
 *   → 否则拼接 WHERE tenant_id = null → SQL报错
 *
 * ⚠️ 正常租户：
 *   当 SecurityContext.getTenantId() > 0 时
 *   → 代表普通租户 → 受隔离限制 → 只能看自己的数据
 *   → ignoreTable() 返回 false → 拦截器拼接 WHERE tenant_id = 100 → 隔离
 *
 * ⚠️ 拼接效果：
 *   SELECT * FROM sys_user WHERE username = 'admin'
 *   → 自动变成：
 *   SELECT * FROM sys_user WHERE username = 'admin' AND tenant_id = 100
 *   → 每个租户只能查到自己的数据 → SaaS隔离生效
 */
@Slf4j
@Component
public class TenantLineHandlerImpl implements TenantLineHandler {

    /**
     * 获取当前租户ID — 拦截器拼接 WHERE tenant_id = ? 时调用
     *
     * 返回值是 JSqlParser 的 Expression 对象（不是直接返回 Long）
     * → 因为拦截器操作的是SQL语法树 → 需要Expression类型的节点
     * → LongValue 就是SQL里的数字常量 → 如 WHERE tenant_id = 100
     *
     * ⚠️ 如果 SecurityContext.getTenantId() 为 null：
     *   → 非登录场景 → ignoreTable已经放行 → 不会走到这里
     *   → 但为了安全，还是返回 SUPER_TENANT_ID → 防止SQL拼接 null
     */
    @Override
    public Expression getTenantId() {
        Long tenantId = SecurityContext.getTenantId();
        if (tenantId == null) {
            tenantId = MybatisConstant.SUPER_TENANT_ID;
        }
        return new LongValue(tenantId);
    }

    /**
     * 获取租户字段名 — 拦截器拼接 WHERE tenant_id = ? 时用这个字段名
     *
     * 默认值就是 "tenant_id" → 和 MybatisConstant.TENANT_ID_FIELD 一致
     * → 显式返回常量 → 更清晰
     */
    @Override
    public String getTenantIdColumn() {
        return MybatisConstant.TENANT_ID_FIELD;
    }

    /**
     * 是否忽略该表的租户过滤 — 返回true则不拼接 WHERE tenant_id = ?
     *
     * 忽略的场景：
     *   1. 超级租户（tenantId == 0） → 平台管理员看所有数据 → 不隔离
     *   2. 无租户上下文（tenantId == null） → 非登录场景 → 不隔离
     *   3. 特定表名 → 如 sys_tenant（租户表本身不应被过滤）
     */
    @Override
    public boolean ignoreTable(String tableName) {
        // 超级租户或无租户上下文 → 放行所有表
        Long tenantId = SecurityContext.getTenantId();
        if (tenantId == null || MybatisConstant.SUPER_TENANT_ID.equals(tenantId)) {
            return true;
        }

        // 租户表本身不应被过滤 → 否则管理员只能看到自己所在的租户
        if (MybatisConstant.IGNORE_TENANT_TABLE.equals(tableName)) {
            return true;
        }

        // 其他表 → 正常隔离
        return false;
    }
}
