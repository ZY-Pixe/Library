package com.lib.service.impl;

import com.lib.mapper.UserMapper;
import com.lib.service.RbacService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * RBAC 权限查询服务实现。
 *
 * <p>联表 SQL 写在 UserMapper 的 @Select 里，这里只做一层薄封装，
 * 便于 AuthService 与将来可能加入的缓存（如 Redis）解耦。</p>
 */
@Service
public class RbacServiceImpl implements RbacService {

    private final UserMapper userMapper;

    public RbacServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public List<String> listRoleCodes(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return userMapper.listRoleCodesByUserId(userId);
    }

    @Override
    public List<String> listPermissionCodes(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return userMapper.listPermissionCodesByUserId(userId);
    }
}
