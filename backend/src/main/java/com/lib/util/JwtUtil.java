package com.lib.util;

import com.lib.common.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * JWT 令牌工具，负责签发与解析。
 */
@Component
public class JwtUtil {

    /** 访问令牌有效期，默认 15 分钟。 */
    @Value("${app.jwt.expire-millis:900000}")
    private long expireMillis;

    @Value("${app.jwt.secret:}")
    private String secret;
    private final SecretKey temporaryKey = Jwts.SIG.HS256.key().build();

    private SecretKey key() {
        return secret == null || secret.isBlank() ? temporaryKey : Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发令牌，把 RBAC 的角色与权限编码一并写进 claims。
     *
     * @param user 当前登录用户（含 roles / permissions）
     * @return JWT 字符串
     */
    public String generateToken(LoginUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expireMillis);

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getUserId());
        claims.put("tokenType", "access");
        claims.put("username", user.getUsername());
        claims.put("nickname", user.getNickname());
        claims.put("roles", user.getRoles() == null ? List.of() : user.getRoles());
        claims.put("permissions", user.getPermissions() == null ? List.of() : user.getPermissions());

        return Jwts.builder()
                .claims(claims)
                .subject(user.getUsername())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key())
                .compact();
    }

    /**
     * 解析令牌，失败或已过期返回 null。
     */
    public Claims parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return "access".equals(claims.get("tokenType")) ? claims : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 解析令牌，允许已过期（签名仍必须有效），供 refresh-token 换发新令牌使用。
     */
    public Claims parseRefreshToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return "refresh".equals(claims.get("tokenType")) ? claims : null;
        } catch (Exception e) {
            return null;
        }
    }

    public String generateRefreshToken(LoginUser user) {
        Date now = new Date();
        return Jwts.builder().claim("userId", user.getUserId()).claim("tokenType", "refresh")
                .issuedAt(now).expiration(new Date(now.getTime() + 604800000L)).signWith(key()).compact();
    }

    /**
     * 从 claims 里安全取出字符串列表。
     *
     * <p>JJWT 反序列化 JSON 数组得到的是 {@code ArrayList<Object>}，
     * 直接强转 {@code List<String>} 会在使用时抛 ClassCastException，
     * 因此逐元素过滤并转换。</p>
     */
    @SuppressWarnings("unchecked")
    public static List<String> stringList(Claims claims, String key) {
        Object value = claims == null ? null : claims.get(key);
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        return list.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    /**
     * 从 Authorization 头中提取令牌（去掉 Bearer 前缀）。
     */
    public String resolveToken(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        if (header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return header.trim();
    }

    /**
     * 令牌过期时间戳（毫秒），用于前端刷新判断。
     */
    public long getExpireMillis() {
        return expireMillis;
    }
}
