package com.kunlun.auth.model.vo;

import com.kunlun.common.security.context.Realm;
import lombok.Data;

/** 登录返回 */
@Data
public class LoginVO {
    /** JWT Token（前端存起来，后续请求放 Authorization 头） */
    private String token;
    private Long userId;
    private String userName;
    private Long tenantId;
    /** 用户域（platform/tenant/user），前端据此做登录入口分流（本阶段未启用平台分流，预留） */
    private Realm realm;
}
