package com.kunlun.common.log.annotation;

import com.kunlun.common.log.enums.OperationType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 审计日志注解 — 标在 Controller 方法上，自动记录操作日志
 *
 * 用法：
 *   @AuditLog(module = "用户管理", value = "新增用户", type = OperationType.INSERT)
 *   @PostMapping("/user")
 *   public Result add(@RequestBody User user) { ... }
 *
 *   → 被调用时，AuditLogAspect 自动拦截 → 记录审计日志
 *
 * ⚠️ 注解四件套（必须这么写）：
 *   @Target(METHOD)        → 只能标在方法上
 *   @Retention(RUNTIME)    → 运行时保留（切面靠反射读，必须 RUNTIME，否则取不到）
 *   @Documented            → 出现在 javadoc 里（规范）
 *
 * ⚠️ 为什么 @Target 只给 METHOD 不给 TYPE？
 *   目前只支持方法级标注（@AuditLog 标在具体方法上）
 *   将来要支持类级（整个 Controller 都记日志）再加 TYPE → 渐进式，先不提前做
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /**
     * 操作模块 — 标注当前操作属于哪个功能模块（如 "用户管理"、"角色管理"）
     */
    String module() default "";

    /**
     * 操作描述 — 这个方法干了什么（如 "新增用户"、"重置密码"）
     * value 是注解的默认属性，写法可简写成 @AuditLog("新增用户")
     */
    String value() default "";

    /**
     * 操作类型 — QUERY/INSERT/UPDATE/DELETE/...
     */
    OperationType type() default OperationType.OTHER;

    /**
     * 是否记录请求参数 — 默认 true
     * ⚠️ 参数可能很大（如大文件上传）→ 大参数场景设 false 避免日志爆炸
     */
    boolean recordParam() default true;

    /**
     * 是否记录响应结果 — 默认 false
     * ⚠️ 结果通常很大（如分页列表）→ 默认不记录，需要时手动开启
     */
    boolean recordResult() default false;
}
