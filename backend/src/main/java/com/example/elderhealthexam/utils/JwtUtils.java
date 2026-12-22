package com.example.elderhealthexam.utils;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 工具类（基于 jjwt 0.12.x API）。
 *
 * <p>HS256 算法要求密钥长度至少 256 bit（32 字节），否则 {@link Keys#hmacShaKeyFor} 会抛异常。</p>
 */
@Slf4j
@Component
public class JwtUtils {

    /** 载荷中的用户名字段 */
    public static final String CLAIM_USERNAME = "username";
    /** 载荷中的用户 ID 字段 */
    public static final String CLAIM_USER_ID = "userId";
    /** 载荷中的角色字段 */
    public static final String CLAIM_ROLE = "role";

    private final SecretKey secretKey;
    private final long expireMillis;
    private final String issuer;

    public JwtUtils(@Value("${jwt.secret}") String secret,
                    @Value("${jwt.expire:86400000}") long expireMillis,
                    @Value("${jwt.issuer:elder-health-exam}") String issuer) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "jwt.secret 长度不足：HS256 至少需要 32 字节（当前 " + keyBytes.length + " 字节），请修改 application.yml");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.expireMillis = expireMillis;
        this.issuer = issuer;
    }

    /**
     * 生成 Token。
     *
     * @param userId   用户 ID
     * @param username 用户名
     * @param role     角色编码
     * @return 签名后的 JWT 字符串
     */
    public String createToken(Long userId, String username, String role) {
        Date now = new Date();
        Date expiration = new Date(now.getTime() + expireMillis);

        Map<String, Object> claims = new HashMap<>(4);
        claims.put(CLAIM_USER_ID, userId);
        claims.put(CLAIM_USERNAME, username);
        claims.put(CLAIM_ROLE, role);

        return Jwts.builder()
                .claims(claims)
                .subject(String.valueOf(userId))
                .issuer(issuer)
                .issuedAt(now)
                .expiration(expiration)
                // 显式指定 HS256。若只写 signWith(secretKey)，jjwt 会按密钥长度自动推断算法：
                // 48 字节 -> HS384，64 字节 -> HS512，与文档声称的 HS256 不一致。
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析并校验 Token。
     *
     * @param token JWT 字符串
     * @return 载荷 Claims，解析失败返回 {@code null}
     */
    public Claims parseToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(secretKey)   // 0.12.x：替代已废弃的 setSigningKey
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            log.warn("Token 已过期: {}", e.getMessage());
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Token 解析失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 校验 Token 是否有效（签名正确且未过期）。
     */
    public boolean validateToken(String token) {
        return parseToken(token) != null;
    }

    /**
     * 判断 Token 是否因过期而失效。
     */
    public boolean isExpired(String token) {
        try {
            Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token);
            return false;
        } catch (ExpiredJwtException e) {
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public Long getUserId(String token) {
        Claims claims = parseToken(token);
        if (claims == null) {
            return null;
        }
        Object userId = claims.get(CLAIM_USER_ID);
        return userId == null ? null : Long.valueOf(userId.toString());
    }

    public String getUsername(String token) {
        Claims claims = parseToken(token);
        return claims == null ? null : claims.get(CLAIM_USERNAME, String.class);
    }

    public String getRole(String token) {
        Claims claims = parseToken(token);
        return claims == null ? null : claims.get(CLAIM_ROLE, String.class);
    }

    /**
     * Token 有效期（毫秒），可用于前端展示或 Redis 过期时间对齐。
     */
    public long getExpireMillis() {
        return expireMillis;
    }
}
