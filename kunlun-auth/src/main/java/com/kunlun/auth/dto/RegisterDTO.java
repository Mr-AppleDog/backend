package com.kunlun.auth.dto;

import lombok.Data;

/** 注册入参 */
@Data
public class RegisterDTO {
    private String username;
    private String password;
    private String realName;
    private String phone;
}
