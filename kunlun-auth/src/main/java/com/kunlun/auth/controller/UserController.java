package com.kunlun.auth.controller;

import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.auth.service.UserService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.security.context.SecurityContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户接口 — 列表查询 / 当前用户信息
 *
 * 合并了步骤17的 /user/list 和步骤16的 /user/info
 */
@Tag(name = "用户", description = "用户管理")
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "用户列表查询")
    @GetMapping("/list")
    public Result<PageResult<User>> listUsers(UserCriteria criteria,
                                               @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                               @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(userService.listUsers(criteria, pageNum, pageSize));
    }

    @Operation(summary = "获取当前用户信息 — 用户+角色+权限")
    @GetMapping("/info")
    public Result<UserInfoVO> getUserInfo() {
        Long userId = SecurityContext.getUserId();
        return Result.success(userService.getUserInfo(userId));
    }
}
