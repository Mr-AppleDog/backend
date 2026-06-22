package com.kunlun.auth.controller;

import com.kunlun.auth.dto.LoginDTO;
import com.kunlun.auth.dto.RegisterDTO;
import com.kunlun.auth.service.UserService;
import com.kunlun.auth.vo.LoginVO;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口 — 注册 / 登录
 */
@Tag(name = "认证", description = "注册、登录")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @Operation(summary = "用户注册")
    @AuditLog(module = "认证", value = "用户注册", type = OperationType.INSERT)
    @PostMapping("/register")
    public Result<Long> register(@RequestBody RegisterDTO dto) {
        return Result.success(userService.register(dto));
    }

    @Operation(summary = "用户登录")
    @AuditLog(module = "认证", value = "用户登录", type = OperationType.LOGIN, recordParam = false)
    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody LoginDTO dto) {
        return Result.success(userService.login(dto));
    }
}
