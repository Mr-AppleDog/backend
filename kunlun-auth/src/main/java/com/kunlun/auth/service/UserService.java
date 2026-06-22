package com.kunlun.auth.service;

import com.kunlun.auth.dto.LoginDTO;
import com.kunlun.auth.dto.RegisterDTO;
import com.kunlun.auth.entity.User;
import com.kunlun.auth.vo.LoginVO;
import com.kunlun.common.mybatis.service.BaseService;

/**
 * 用户服务接口 — extends BaseService<User> 自动拥有 CRUD 方法
 * 业务方法（注册/登录）在这里声明
 */
public interface UserService extends BaseService<User> {

    /** 注册 — 返回新用户ID */
    Long register(RegisterDTO dto);

    /** 登录 — 返回 Token + 用户信息 */
    LoginVO login(LoginDTO dto);
}
