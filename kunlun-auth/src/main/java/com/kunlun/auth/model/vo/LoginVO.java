package com.kunlun.auth.model.vo;

import lombok.Data;

/** 登录返回 */
@Data
public class LoginVO {
    /** JWT Token（前端存起来，后续请求放 Authorization 头） */
    private String token;
    private Long userId;
    private String userName;
    private Long tenantId;
}
