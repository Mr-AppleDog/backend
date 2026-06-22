package com.kunlun.common.log.aspect;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.ObjectUtil;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.security.context.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * 审计日志切面 — 拦截所有标了 @AuditLog 的方法，自动记录操作日志
 *
 * 工作原理（AOP 环绕通知）：
 *   1. 方法被调用 → Around 拦截 → 记录开始时间
 *   2. 执行原方法（joinPoint.proceed）
 *   3. 方法返回 → 记成功日志
 *      方法抛异常 → 记失败日志 → 把异常继续抛出（不能吞异常）
 *   4. 计算耗时 → 输出审计日志
 *
 * ⚠️ 为什么用 @Around 不用 @Before/@After？
 *   @Before/@After 只能"附加"，拿不到方法返回值，也抓不住异常
 *   @Around 包住整个方法 → 能拿到"入参 + 返回值 + 异常 + 耗时" → 审计需要全部
 *
 * ⚠️ 为什么用 try-finally 记录？
 *   无论方法成功还是抛异常，都要记日志
 *   → finally 块保证"一定记录" → 不会因为异常导致日志丢失
 *
 * ⚠️ 异常必须 re-throw：
 *   catch 到异常后 → 记完日志 → 必须把异常 throw 出去
 *   → 不能在切面里"吞掉"业务异常 → 否则 Controller 收不到异常 → @ExceptionHandler 不生效
 *
 * @Aspect → 声明这是个切面
 * @Component → 让 Spring 扫描管理
 * @Slf4j → 用 log.info / log.error 输出日志
 */
@Slf4j
@Aspect
@Component
public class AuditLogAspect {

    /**
     * 切点 — 匹配所有标了 @AuditLog 的方法
     *
     * @annotation(全限定类名) → Spring AOP 的注解匹配表达式
     * 这里只定义切点，不写处理逻辑 → 处理逻辑放在 @Around 方法里
     */
    @Pointcut("@annotation(com.kunlun.common.log.annotation.AuditLog)")
    public void auditLogPointcut() {
    }

    /**
     * 环绕通知 — 包住被 @AuditLog 标注的方法
     *
     * @param joinPoint 连接点 → 能拿到方法签名、入参、执行方法
     */
    @Around("auditLogPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        // 1. 从方法签名上取 @AuditLog 注解（反射读取）
        AuditLog auditLog = getAuditLog(joinPoint);

        // 没取到注解 → 理论上不会发生（切点已过滤），防御一下
        if (ObjectUtil.isNull(auditLog)) {
            return joinPoint.proceed();
        }

        long start = System.currentTimeMillis();
        Object result = null;
        Throwable error = null;

        try {
            // 2. 执行目标方法
            result = joinPoint.proceed();
            return result;
        } catch (Throwable t) {
            // 3. 抓住异常 → 记下 → 继续抛（不吞）
            error = t;
            throw t;
        } finally {
            // 4. 无论成功失败，都记录审计日志
            long cost = System.currentTimeMillis() - start;
            record(joinPoint, auditLog, result, error, cost);
        }
    }

    /**
     * 从连接点的方法上取 @AuditLog 注解
     *
     * 为什么用反射取，不用 @annotation(auditLog) 参数绑定？
     *   参数绑定要求编译保留参数名（-parameters）→ 依赖编译配置
     *   反射取更直观：方法 → getAnnotation → 拿到注解 → 新手也能理解
     */
    private AuditLog getAuditLog(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        return signature.getMethod().getAnnotation(AuditLog.class);
    }

    /**
     * 记录审计日志 — 成功记 info，失败记 error
     */
    private void record(ProceedingJoinPoint joinPoint, AuditLog auditLog,
                        Object result, Throwable error, long cost) {
        // 操作人 — 从 SecurityContext 取（无登录场景为 null）
        Long userId = SecurityContext.getUserId();
        String userName = SecurityContext.getUserName();
        Long tenantId = SecurityContext.getTenantId();

        // 参数 — recordParam=true 才记录（大参数场景可关闭）
        String params = auditLog.recordParam()
                ? Arrays.toString(joinPoint.getArgs())
                : "-";

        // 类名 + 方法名 — 定位是哪个接口
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String className = signature.getDeclaringType().getSimpleName();
        String methodName = signature.getName();

        // 成功 / 失败
        boolean success = ObjectUtil.isNull(error);

        if (success) {
            // 结果 — recordResult=true 才记录（结果通常很大，默认关）
            String resultStr = (auditLog.recordResult() && ObjectUtil.isNotNull(result))
                    ? Convert.toStr(result)
                    : "-";
            log.info("[AUDIT] 模块={} | 操作={} | 类型={} | 结果=success | 用户={}(id={}) | 租户={} | 接口={}.{} | 参数={} | 返回={} | 耗时={}ms",
                    auditLog.module(), auditLog.value(), auditLog.type().getDesc(),
                    userName, userId, tenantId,
                    className, methodName,
                    params, resultStr, cost);
        } else {
            log.error("[AUDIT] 模块={} | 操作={} | 类型={} | 结果=fail | 用户={}(id={}) | 租户={} | 接口={}.{} | 参数={} | 耗时={}ms | 异常={}: {}",
                    auditLog.module(), auditLog.value(), auditLog.type().getDesc(),
                    userName, userId, tenantId,
                    className, methodName,
                    params, cost,
                    error.getClass().getSimpleName(), error.getMessage());
        }
    }
}
