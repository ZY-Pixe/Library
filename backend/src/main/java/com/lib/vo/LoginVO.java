package com.lib.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 登录结果，字段与 vue-pure-admin 的 DataInfo 对齐。
 */
@Data
public class LoginVO implements Serializable {

    /** 用户ID */
    private Long userId;

    /** 用户名 */
    private String username;

    /** 昵称 */
    private String nickname;

    /** 头像 */
    private String avatar;

    /** 角色编码列表（RBAC user_role + role） */
    private List<String> roles;

    /** 权限编码列表（RBAC role_permission + permission），用于菜单与按钮级鉴权 */
    private List<String> permissions;

    /** 访问令牌 */
    private String accessToken;

    /** 刷新令牌，本项目与 accessToken 同值，由 /api/auth/refresh-token 换发新令牌 */
    private String refreshToken;

    /** 令牌过期时间戳（毫秒） */
    private Long expires;
}
