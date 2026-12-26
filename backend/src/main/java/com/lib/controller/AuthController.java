package com.lib.controller;

import com.lib.common.LoginUser;
import com.lib.common.Result;
import com.lib.dto.LoginRequest;
import com.lib.dto.RefreshTokenRequest;
import com.lib.service.AuthService;
import com.lib.vo.LoginVO;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * 登录，签发 JWT。
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        return Result.success("登录成功", authService.login(request));
    }

    /**
     * 刷新令牌，重新查库签发，权限变更后立即生效。
     */
    @PostMapping("/refresh-token")
    public Result<LoginVO> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        return Result.success("刷新成功", authService.refresh(request.getRefreshToken()));
    }

    /**
     * 获取当前登录用户信息（含 RBAC 角色与权限编码）。
     */
    @GetMapping("/me")
    public Result<LoginUser> me() {
        return Result.success(LoginUser.require());
    }
}
