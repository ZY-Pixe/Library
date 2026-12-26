package com.lib.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 登录请求。
 */
@Data
public class LoginRequest {

    /** 用户名 */
    @NotBlank(message = "请输入用户名")
    private String username;

    /** 密码 */
    @NotBlank(message = "请输入密码")
    private String password;
}
