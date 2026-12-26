package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.dto.LoginRequest;
import com.lib.entity.User;
import com.lib.mapper.UserMapper;
import com.lib.service.AuthService;
import com.lib.service.RbacService;
import com.lib.util.JwtUtil;
import com.lib.vo.LoginVO;
import io.jsonwebtoken.Claims;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 认证服务实现。
 *
 * <p>登录成功后通过 RbacService 从 RBAC 五张表联表查出角色与权限编码，
 * 同时写入 JWT claims 与 LoginVO，供后端鉴权和前端菜单 / 按钮使用。</p>
 */
@Service
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;
    private final RbacService rbacService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthServiceImpl(UserMapper userMapper, JwtUtil jwtUtil, RbacService rbacService) {
        this.userMapper = userMapper;
        this.jwtUtil = jwtUtil;
        this.rbacService = rbacService;
    }

    @Override
    public LoginVO login(LoginRequest request) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, request.getUsername()));

        // 用户不存在与密码错误返回相同提示，避免暴露账号是否存在
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(401, "用户名或密码错误");
        }

        checkEnabled(user);

        // 记录最后登录时间
        User update = new User();
        update.setUserId(user.getUserId());
        update.setLastLoginAt(LocalDateTime.now());
        userMapper.updateById(update);

        return buildLoginVO(user);
    }

    @Override
    public LoginVO refresh(String refreshToken) {
        Claims claims = jwtUtil.parseRefreshToken(refreshToken);
        Object userId = claims == null ? null : claims.get("userId");
        if (userId == null) {
            throw new BusinessException(401, "刷新令牌无效，请重新登录");
        }
        User user = userMapper.selectById(Long.valueOf(userId.toString()));
        if (user == null) {
            throw new BusinessException(401, "账号不存在，请重新登录");
        }
        checkEnabled(user);
        // 重新查一次角色与权限，管理员调整授权后无需用户重新登录即可生效
        return buildLoginVO(user);
    }

    @Override
    public User getByUsername(String username) {
        return userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));
    }

    private void checkEnabled(User user) {
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BusinessException(403, "账号已被禁用，请联系管理员");
        }
    }

    /**
     * 组装登录结果：查 RBAC 权限 → 签发 JWT → 填充 VO。
     */
    private LoginVO buildLoginVO(User user) {
        List<String> roles = rbacService.listRoleCodes(user.getUserId());
        List<String> permissions = rbacService.listPermissionCodes(user.getUserId());

        LoginUser loginUser = new LoginUser(
                user.getUserId(), user.getUsername(), user.getNickname(), roles, permissions);
        String token = jwtUtil.generateToken(loginUser);

        LoginVO vo = new LoginVO();
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setRoles(roles);
        vo.setPermissions(permissions);
        vo.setAccessToken(token);
        vo.setRefreshToken(jwtUtil.generateRefreshToken(loginUser));
        vo.setExpires(System.currentTimeMillis() + jwtUtil.getExpireMillis());
        return vo;
    }
}
