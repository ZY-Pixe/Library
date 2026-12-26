package com.lib.config;

import com.lib.common.LoginUser;
import com.lib.entity.User;
import com.lib.mapper.UserMapper;
import com.lib.service.RbacService;
import com.lib.util.JwtUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 认证与鉴权拦截器：解析 JWT，把当前用户（含 RBAC 角色 / 权限）放入 ThreadLocal，
 * 再按 {@link RequireLogin}、{@link RequirePermission} 注解做两级校验。
 */
@Slf4j
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final RbacService rbacService;

    public AuthInterceptor(JwtUtil jwtUtil, UserMapper userMapper, RbacService rbacService) {
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
        this.rbacService = rbacService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        LoginUser.clear();
        // 放行非 Controller 方法（如静态资源）
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        // CORS 预检请求直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = jwtUtil.resolveToken(request.getHeader("Authorization"));
        Claims claims = token == null ? null : jwtUtil.parseToken(token);

        if (claims != null) {
            Object userId = claims.get("userId");
            if (userId != null) {
                try {
                    Long id = Long.valueOf(userId.toString());
                    User user = userMapper.selectById(id);
                    if (user != null && Integer.valueOf(1).equals(user.getStatus())) {
                        LoginUser.set(new LoginUser(id, user.getUsername(), user.getNickname(),
                                rbacService.listRoleCodes(id), rbacService.listPermissionCodes(id)));
                    }
                } catch (NumberFormatException ignored) {
                    LoginUser.clear();
                }
            }
        }

        HandlerMethod method = (HandlerMethod) handler;
        boolean needLogin = method.hasMethodAnnotation(RequireLogin.class)
                || method.getBeanType().isAnnotationPresent(RequireLogin.class);
        RequirePermission required = method.getMethodAnnotation(RequirePermission.class);
        if (required == null) {
            required = method.getBeanType().getAnnotation(RequirePermission.class);
        }
        // 标了权限注解的接口隐含要求登录
        if (required != null) {
            needLogin = true;
        }

        LoginUser current = LoginUser.current();
        if (needLogin && current == null) {
            log.warn("未登录访问受限接口：{} {}，来源 IP {}", request.getMethod(),
                    request.getRequestURI(), clientIp(request));
            writeError(response, 401, "登录已失效，请重新登录");
            return false;
        }

        if (required != null && !current.hasPermission(required.value())) {
            log.warn("权限不足被拦截：{} {}，用户 {}（角色 {}），缺少权限 {}",
                    request.getMethod(), request.getRequestURI(), current.getUsername(),
                    current.getRoles(), required.value());
            writeError(response, 403, "没有操作权限：" + required.value());
            LoginUser.clear();
            return false;
        }
        return true;
    }

    /**
     * 取客户端 IP，方便排查越权请求来源（反向代理场景取 X-Forwarded-For 的第一段）。
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private void writeError(HttpServletResponse response, int code, String message) throws Exception {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"code\":" + code + ",\"message\":\"" + message + "\",\"data\":null}");
    }

    /**
     * 请求结束后清理 ThreadLocal，避免线程复用时把上一个请求的用户信息带到下一个请求。
     *
     * 请求结束后清理当前用户。
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        LoginUser.clear();
    }
}
