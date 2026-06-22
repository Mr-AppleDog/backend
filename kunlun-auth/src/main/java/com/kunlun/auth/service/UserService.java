package com.kunlun.auth.service;

import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.dto.LoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.service.BaseService;

/**
 * 用户服务接口 — extends BaseService<User> 自动拥有 CRUD 方法
 * 业务方法（注册/登录/列表查询/用户信息）在这里声明
 */
public interface UserService extends BaseService<User> {

    /** 注册 — 返回新用户ID */
    Long register(RegisterDTO dto);

    /** 登录 — 返回 Token + 用户信息 */
    LoginVO login(LoginDTO dto);

    /** 用户列表查询 — Criteria + 分页 */
    PageResult<User> listUsers(UserCriteria criteria, int pageNum, int pageSize);

    /** 获取当前用户信息 — 用户 + 角色 + 权限标识列表 */
    UserInfoVO getUserInfo(Long userId);
}
