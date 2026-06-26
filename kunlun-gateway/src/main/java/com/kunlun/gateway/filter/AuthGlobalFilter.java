package com.kunlun.gateway.filter;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ArrayUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kunlun.gateway.constant.GatewayConstant;
import com.kunlun.gateway.model.GatewayResponse;
import com.kunlun.gateway.util.GatewayJwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 网关全局鉴权过滤器 — 边缘鉴权（在请求转发到下游服务之前校验 JWT）
 *
 * 职责：
 *   1. OPTIONS 预检 + 白名单（登录/注册） → 直接放行
 *   2. 取 Authorization 头 → 解析验签 token → 失败返回 401 JSON（在网关层挡掉非法请求）
 *   3. 成功 → 注入 X-User-Id / X-User-Name / X-Tenant-Id 身份头，并原样透传 token
 *
 * ⚠️ token 原样透传（不剥离）：下游 auth/base 的 JwtAuthenticationFilter 仍自解析 token，
 *   这样下游零改动即可联调。注入的身份头为「前瞻性」：将来下游信任网关后直接读这些头。
 *
 * ⚠️ 用 h.set() 覆盖（而非 add 追加）注入身份头：防止客户端伪造 X-User-Id 头导致下游读到假身份。
 *
 * ⚠️ 零魔法值：header/claim/白名单/错误码全部来自 GatewayConstant（规则3/规则5）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private final GatewayJwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // 1. OPTIONS 预检直接放行（globalcors 已处理 CORS，双保险）
        if (request.getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }

        // 2. 白名单放行（登录/注册等公开路径）
        if (isWhitelisted(path)) {
            return chain.filter(exchange);
        }

        // 2b. 拒外部 RPC（/rpc/v1/** 仅服务间 Feign 直连不经网关，外部打过来直接 403）
        if (path.startsWith(GatewayConstant.RPC_PATH_PREFIX)) {
            return forbidden(exchange, GatewayConstant.MSG_RPC_FORBIDDEN);
        }

        // 3. 取 Authorization 头，判断 "Bearer " 前缀
        String authHeader = request.getHeaders().getFirst(GatewayConstant.HEADER_AUTHORIZATION);
        if (StrUtil.isBlank(authHeader) || !authHeader.startsWith(GatewayConstant.TOKEN_PREFIX)) {
            return unauthorized(exchange, GatewayConstant.MSG_UNAUTHORIZED);
        }
        String token = authHeader.substring(GatewayConstant.TOKEN_PREFIX.length());

        // 4. 解析验签 token → 失败转 401
        Claims claims;
        try {
            claims = jwtUtil.parse(token);
        } catch (JwtException e) {
            log.warn("网关鉴权失败 path={}, err={}", path, e.getMessage());
            return unauthorized(exchange, GatewayConstant.MSG_UNAUTHORIZED);
        }

        // 5. 成功 → 用 set() 覆盖注入身份头并放行（token 原样透传，下游继续自解析）
        // todo 为什么取出来然后重新覆盖
        String userId   = String.valueOf(claims.get(GatewayConstant.CLAIM_USER_ID));
        String tenantId = String.valueOf(claims.get(GatewayConstant.CLAIM_TENANT_ID));
        String userName = claims.get(GatewayConstant.CLAIM_USER_NAME, String.class);

        ServerHttpRequest mutated = request.mutate()
                .headers(h -> {
                    h.set(GatewayConstant.HEADER_USER_ID, userId);
                    h.set(GatewayConstant.HEADER_TENANT_ID, tenantId);
                    if (StrUtil.isNotBlank(userName)) {
                        h.set(GatewayConstant.HEADER_USER_NAME, userName);
                    }
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    /** 在路由转发之前完成鉴权（数字越小越早执行） */
    @Override
    public int getOrder() {
        return -100;
    }

    // ===== 内部方法 =====

    /** 白名单精确匹配（公开路径少，精确比正则更可控） */
    private boolean isWhitelisted(String path) {
        if (ArrayUtil.isEmpty(GatewayConstant.WHITELIST)) {
            return false;
        }
        for (String white : GatewayConstant.WHITELIST) {
            if (path.equals(white)) {
                return true;
            }
        }
        return false;
    }

    /** 返回 401 JSON（结构同下游 Result.fail） */
    private Mono<Void> unauthorized(ServerWebExchange exchange, String msg) {
        return reject(exchange, HttpStatus.UNAUTHORIZED, GatewayConstant.CODE_UNAUTHORIZED, msg);
    }

    /** 返回 403 JSON（拒外部 RPC 等） */
    private Mono<Void> forbidden(ServerWebExchange exchange, String msg) {
        return reject(exchange, HttpStatus.FORBIDDEN, GatewayConstant.CODE_FORBIDDEN, msg);
    }

    /** 统一返回错误 JSON（结构同下游 Result.fail） */
    // 这里为什么要手写返回请求体
    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, int code, String msg) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        GatewayResponse<Void> body = GatewayResponse.fail(code, msg);
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            // 极端情况兜底（objectMapper 序列化失败），手写同结构 JSON
            json = "{\"code\":" + code + ",\"msg\":\"" + msg + "\",\"data\":null}";
        }
        DataBuffer buffer = response.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
