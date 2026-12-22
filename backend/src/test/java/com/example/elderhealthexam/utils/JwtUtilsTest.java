package com.example.elderhealthexam.utils;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link JwtUtils} 单元测试（不依赖 Spring 容器与数据库）。
 */
class JwtUtilsTest {

    /** HS256 至少需要 32 字节 */
    private static final String SECRET = "unit-test-secret-key-for-jwt-0123456789abcdef";

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils(SECRET, 60_000L, "elder-health-exam");
    }

    @Test
    @DisplayName("生成的 token 可以被正确解析，且载荷字段完整")
    void shouldCreateAndParseToken() {
        String token = jwtUtils.createToken(1L, "admin", "SYS_ADMIN");

        assertNotNull(token);
        // JWT 由三段组成：header.payload.signature
        assertEquals(3, token.split("\\.").length);

        Claims claims = jwtUtils.parseToken(token);
        assertNotNull(claims);
        assertEquals(1L, ((Number) claims.get(JwtUtils.CLAIM_USER_ID)).longValue());
        assertEquals("admin", claims.get(JwtUtils.CLAIM_USERNAME));
        assertEquals("SYS_ADMIN", claims.get(JwtUtils.CLAIM_ROLE));
        assertEquals("1", claims.getSubject());
        assertEquals("elder-health-exam", claims.getIssuer());
    }

    @Test
    @DisplayName("签名算法固定为 HS256，不随密钥长度漂移")
    void shouldAlwaysUseHs256() {
        // 分别用 32 / 48 / 64 字节密钥，验证算法均为 HS256。
        // 若不显式指定算法，jjwt 会按密钥长度推断为 HS256/HS384/HS512。
        int[] lengths = {32, 48, 64};
        for (int len : lengths) {
            String secret = "x".repeat(len);
            JwtUtils utils = new JwtUtils(secret, 60_000L, "elder-health-exam");
            String token = utils.createToken(1L, "admin", "SYS_ADMIN");

            String header = new String(java.util.Base64.getUrlDecoder()
                    .decode(token.split("\\.")[0]), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(header.contains("\"alg\":\"HS256\""),
                    "密钥长度 " + len + " 字节时算法应为 HS256，实际 header=" + header);
        }
    }

    @Test
    @DisplayName("便捷取值方法返回正确结果")
    void shouldExtractConvenienceGetters() {
        String token = jwtUtils.createToken(42L, "doctor", "DOCTOR");

        assertEquals(42L, jwtUtils.getUserId(token));
        assertEquals("doctor", jwtUtils.getUsername(token));
        assertEquals("DOCTOR", jwtUtils.getRole(token));
        assertTrue(jwtUtils.validateToken(token));
    }

    @Test
    @DisplayName("被篡改的 token 校验失败")
    void shouldRejectTamperedToken() {
        String token = jwtUtils.createToken(1L, "admin", "SYS_ADMIN");
        // 改动签名部分的最后一个字符
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("A") ? "B" : "A");

        assertFalse(jwtUtils.validateToken(tampered));
        assertNull(jwtUtils.parseToken(tampered));
    }

    @Test
    @DisplayName("使用其他密钥签发的 token 校验失败")
    void shouldRejectTokenSignedWithOtherKey() {
        JwtUtils other = new JwtUtils("another-secret-key-0123456789abcdefghijklmn", 60_000L, "elder-health-exam");
        String foreignToken = other.createToken(1L, "admin", "SYS_ADMIN");

        assertFalse(jwtUtils.validateToken(foreignToken));
    }

    @Test
    @DisplayName("已过期的 token 解析返回 null，且 isExpired 为 true")
    void shouldRejectExpiredToken() {
        // 用负数有效期让 exp 落在签发时刻之前，即「签发即过期」。
        // 这里保留 1 秒的余量（-1000ms），避免 exp 与 iat 完全相等时
        // 出现边界抖动（jjwt 允许零时钟偏移，相等不算过期）。
        // 注意：不要用更接近 0 的负值，否则在负载高的机器上会出现偶发失败。
        JwtUtils expiredJwtUtils = new JwtUtils(SECRET, -1_000L, "elder-health-exam");
        String expiredToken = expiredJwtUtils.createToken(1L, "admin", "SYS_ADMIN");

        assertNull(expiredJwtUtils.parseToken(expiredToken));
        assertFalse(expiredJwtUtils.validateToken(expiredToken));
        assertTrue(expiredJwtUtils.isExpired(expiredToken));
    }

    @Test
    @DisplayName("未过期 token 的 isExpired 为 false，且不会与过期判定混淆")
    void shouldNotReportValidTokenAsExpired() {
        String token = jwtUtils.createToken(1L, "admin", "SYS_ADMIN");

        assertFalse(jwtUtils.isExpired(token));
        assertTrue(jwtUtils.validateToken(token));
    }

    @Test
    @DisplayName("密钥长度不足 32 字节时应在启动阶段直接报错")
    void shouldFailFastOnShortSecret() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new JwtUtils("too-short-secret", 60_000L, "elder-health-exam"));
        assertTrue(ex.getMessage().contains("32"));
    }
}
