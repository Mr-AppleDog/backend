package com.kunlun.gateway.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 网关层统一响应体 — 镜像 common-core.Result 的 JSON 结构 {code, msg, data}
 *
 * ⚠️ 为什么不复用 common-core.Result？
 *   common-core 的 GlobalExceptionHandler 引用了 spring-web（@RestControllerAdvice），
 *   拉进网关会带入 Servlet 类引用，与 WebFlux 冲突（详见 网关模块-kunlun-gateway.md §3.1）。网关与所有
 *   kunlun-common-* 解耦 → 自带最小响应体，JSON 输出与 Result 逐字段一致，
 *   前端拦截器不区分响应来自网关还是业务服务。
 *
 * ⚠️ 字段顺序/类型/命名必须与 Result 完全相同（code:int / msg:String / data:Object）
 *   → 前端按统一契约解析。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GatewayResponse<T> {

    private int code;
    private String msg;
    private T data;

    /** 失败响应（网关目前只用 fail） */
    public static <T> GatewayResponse<T> fail(int code, String msg) {
        return new GatewayResponse<>(code, msg, null);
    }
}
