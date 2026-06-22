package com.kunlun.common.core.exception;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.core.response.ResultCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 校验异常拦截器 — 把参数校验异常统一转成 Result.fail(PARAM_VALID_ERROR)
 *
 * 拦截 3 种校验异常：
 *   1. MethodArgumentNotValidException — @RequestBody + @Valid 校验失败（JSON请求体）
 *   2. ConstraintViolationException — @RequestParam / @PathVariable 校验失败
 *   3. BindException — 表单提交校验失败（form-data）
 *
 * 所有校验异常 → 统一返回：
 *   { code: 600, msg: "参数校验失败", data: "username:不能为空; password:长度必须在5-20之间" }
 *
 * ⚠️ 和 GlobalExceptionHandler 分开写：
 *   GlobalExceptionHandler 拦截 BaseException（业务异常）→ Result.fail(errorCode)
 *   ValidationExceptionHandler 拦截校验异常 → Result.fail(PARAM_VALID_ERROR) + 字段明细
 *   → 两个 @RestControllerAdvice 可以共存，Spring 按异常类型匹配 Handler
 *
 * ⚠️ PARAM_VALID_ERROR(600) 的消费者：
 *   这个枚举值在步骤03定义，但一直没人用
 *   → 现在 ValidationExceptionHandler 使用了 → 600 第一次有消费者
 */
@RestControllerAdvice
public class ValidationExceptionHandler {

    /** 拦截 @RequestBody + @Valid 校验失败 — JSON请求体校验 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<String> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        List<FieldError> fieldErrors = e.getBindingResult().getFieldErrors();
        String detail = buildFieldErrorDetail(fieldErrors);
        return Result.of(ResultCode.PARAM_VALID_ERROR, detail);
    }

    /** 拦截 @RequestParam / @PathVariable 校验失败 — 单参数校验 */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<String> handleConstraintViolation(ConstraintViolationException e) {
        Set<ConstraintViolation<?>> violations = e.getConstraintViolations();
        String detail = buildConstraintViolationDetail(violations);
        return Result.of(ResultCode.PARAM_VALID_ERROR, detail);
    }

    /** 拦截表单提交校验失败 — form-data 校验 */
    @ExceptionHandler(BindException.class)
    public Result<String> handleBindException(BindException e) {
        List<FieldError> fieldErrors = e.getBindingResult().getFieldErrors();
        String detail = buildFieldErrorDetail(fieldErrors);
        return Result.of(ResultCode.PARAM_VALID_ERROR, detail);
    }

    // ===== 辅助方法 =====

    /**
     * 把 FieldError 列表拼成可读字符串 — "字段名:错误消息" 格式
     * 使用 Hutool 判空（规则4）：CollUtil.isEmpty(fieldErrors)
     */
    private String buildFieldErrorDetail(List<FieldError> fieldErrors) {
        if (CollUtil.isEmpty(fieldErrors)) {
            return ResultCode.PARAM_VALID_ERROR.getMsg();
        }
        return fieldErrors.stream()
                .map(fe -> fe.getField() + ":" + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
    }

    /**
     * 把 ConstraintViolation 集合拼成可读字符串 — "字段名:错误消息" 格式
     * 使用 Hutool 判空（规则4）：CollUtil.isEmpty(violations), StrUtil.isBlank(fieldName)
     */
    private String buildConstraintViolationDetail(Set<ConstraintViolation<?>> violations) {
        if (CollUtil.isEmpty(violations)) {
            return ResultCode.PARAM_VALID_ERROR.getMsg();
        }
        return violations.stream()
                .map(cv -> {
                    String propertyPath = cv.getPropertyPath().toString();
                    String fieldName = StrUtil.subAfter(propertyPath, ".", true);
                    if (StrUtil.isBlank(fieldName)) {
                        fieldName = propertyPath;
                    }
                    return fieldName + ":" + cv.getMessage();
                })
                .collect(Collectors.joining("; "));
    }
}
