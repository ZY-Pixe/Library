package com.lib.service;

import com.lib.dto.LoginRequest;
import com.lib.entity.User;
import com.lib.vo.LoginVO;

/**
 * 认证服务。
 */
public interface AuthService {

    /**
     * 登录并签发令牌，令牌中携带 RBAC 角色与权限编码。
     */
    LoginVO login(LoginRequest request);

    /**
     * 用刷新令牌换发新令牌。会重新查库，权限变更后立即生效。
     */
    LoginVO refresh(String refreshToken);

    /**
     * 根据用户名查询用户，不存在返回 null。
     */
    User getByUsername(String username);
}
