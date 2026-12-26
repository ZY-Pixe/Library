package com.lib.common;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 当前登录用户信息，由 JWT 拦截器解析后放入 ThreadLocal。
 *
 * <p>roles / permissions 来自 RBAC 五张表联表查询，随 JWT 一同下发，
 * 后端 {@code @RequirePermission} 与前端菜单 / 按钮都基于它们判断。</p>
 */
@Data
@AllArgsConstructor
public class LoginUser {

    /** 用户ID */
    private Long userId;

    /** 用户名 */
    private String username;

    /** 昵称 */
    private String nickname;

    /** 角色编码列表 */
    private List<String> roles;

    /** 权限编码列表 */
    private List<String> permissions;

    /**
     * 判断是否拥有某个角色。
     */
    public boolean hasRole(String role) {
        return roles != null && role != null && roles.contains(role);
    }

    /**
     * 判断是否拥有某个权限码，{@code *:*:*} 为超级通配。
     */
    public boolean hasPermission(String code) {
        if (permissions == null || code == null) {
            return false;
        }
        return permissions.contains(PermissionCodes.ALL) || permissions.contains(code);
    }

    /**
     * 从 ThreadLocal 取出当前登录用户，未登录返回 null。
     */
    public static LoginUser current() {
        return Holder.USER.get();
    }

    /**
     * 获取当前登录用户，未登录直接抛业务异常。
     */
    public static LoginUser require() {
        LoginUser user = current();
        if (user == null) {
            throw new BusinessException(401, "请先登录");
        }
        return user;
    }

    public static void set(LoginUser user) {
        Holder.USER.set(user);
    }

    public static void clear() {
        Holder.USER.remove();
    }

    /**
     * 持有 ThreadLocal 的静态内部类。
     */
    private static final class Holder {
        private static final ThreadLocal<LoginUser> USER = new ThreadLocal<>();
    }
}
