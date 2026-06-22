package com.kunlun.auth.controller;

import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.service.UserService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户接口 — 列表查询 / 当前用户信息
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
        // criteria 由 Spring 自动绑定前端参数：?status=0&realName=张&pageNum=1&pageSize=10
        return Result.success(userService.listUsers(criteria, pageNum, pageSize));
    }
}
