package com.kunlun.auth.controller;

import com.kunlun.auth.model.dto.LoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.service.UserService;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口 — 注册 / 登录
 *
 * ⚠️ @Valid 触发 DTO 上的校验注解：
 *   @Valid @RequestBody RegisterDTO dto
 *   → Spring 在进入方法前 → 先校验 DTO 上的 @NotBlank / @Size / @Pattern
 *   → 校验失败 → 抛 MethodArgumentNotValidException
 *   → ValidationExceptionHandler 捕获 → 返回 Result.fail(PARAM_VALID_ERROR) + 字段明细
 *   → 不合法入参在 Controller 层就被拦住 → 不进 Service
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
    public Result<Long> register(@Valid @RequestBody RegisterDTO dto) {
        return Result.success(userService.register(dto));
    }

    @Operation(summary = "用户登录")
    @AuditLog(module = "认证", value = "用户登录", type = OperationType.LOGIN, recordParam = false)
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.success(userService.login(dto));
    }
}
