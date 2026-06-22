package com.kunlun.common.core.response;

import lombok.Data;

/**
 * 统一响应封装 — 只接受 IErrorCode，零魔法值
 *
 * 设计原则：
 *   1. code 字段类型是 int（JSON输出数字，前端兼容）
 *   2. 成功 → 硬编码 200，不使用枚举（成功永远是200，不需要枚举管理）
 *   3. 失败 → 只通过 IErrorCode（不能用裸数字或裸字符串）
 *   4. msg 必须来自枚举定义，不允许自定义覆盖
 *      → 需要不同消息？定义一个新的枚举值，不要传裸字符串
 *
 * 用法：
 *   成功：         Result.success(user)
 *   失败（通用码）：Result.fail(ResultCode.UNAUTHORIZED)
 *   失败（业务码）：Result.fail(AuthErrorCode.USER_NOT_FOUND)
 *                  ↑ AuthErrorCode 以后在 kunlun-auth 中定义
 */
@Data
public class Result<T> {

    private int code;
    private String msg;
    private T data;

    // ===== 成功 =====

    /** 成功无数据 — 硬编码 200，不引用枚举 */
    public static <T> Result<T> success() {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMsg("操作成功");
        result.setData(null);
        return result;
    }

    /** 成功有数据 — 硬编码 200 */
    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMsg("操作成功");
        result.setData(data);
        return result;
    }

    // ===== 失败 =====

    /** 失败 — 接受任何实现了 IErrorCode 的枚举 */
    public static <T> Result<T> fail(IErrorCode errorCode) {
        return of(errorCode, null);
    }

    // ===== 通用构造 =====

    /** 通用构造 — 通过 IErrorCode 创建 */
    public static <T> Result<T> of(IErrorCode errorCode, T data) {
        Result<T> result = new Result<>();
        result.setCode(errorCode.getCode());
        result.setMsg(errorCode.getMsg());
        result.setData(data);
        return result;
    }
}
