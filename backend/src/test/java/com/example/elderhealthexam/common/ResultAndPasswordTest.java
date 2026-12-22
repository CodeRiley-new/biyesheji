package com.example.elderhealthexam.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统一返回格式与密码加密的测试。
 */
class ResultAndPasswordTest {

    /**
     * init.sql 中内置测试账号的 BCrypt 密文（明文为 123456）。
     * 这个断言可以防止误改 SQL 脚本中的密码哈希导致登录失败。
     */
    private static final String SEED_PASSWORD_HASH =
            "$2a$10$7Ysw87KggHUOgegzNKaeKurqU0fhmuzHl7HSGlDuhqSdtdLXA1MJC";

    @Test
    @DisplayName("Result.success 返回 code=200 且携带数据")
    void shouldBuildSuccessResult() {
        Result<String> result = Result.success("hello");

        assertEquals(200, result.getCode());
        assertEquals("操作成功", result.getMessage());
        assertEquals("hello", result.getData());
    }

    @Test
    @DisplayName("Result.error 携带自定义业务码与消息，data 为 null")
    void shouldBuildErrorResult() {
        Result<Void> result = Result.error(ResultCode.LOGIN_FAILED);

        assertEquals(4010, result.getCode());
        assertEquals("用户名或密码错误", result.getMessage());
        assertNull(result.getData());
    }

    @Test
    @DisplayName("ResultCode 的取值符合约定")
    void shouldHaveExpectedResultCodes() {
        assertEquals(200, ResultCode.SUCCESS.getCode());
        assertEquals(500, ResultCode.FAILED.getCode());
        assertEquals(401, ResultCode.UNAUTHORIZED.getCode());
        assertEquals(403, ResultCode.FORBIDDEN.getCode());
    }

    @Test
    @DisplayName("init.sql 中的密码哈希与明文 123456 匹配")
    void seedPasswordHashShouldMatchPlainPassword() {
        PasswordEncoder encoder = new BCryptPasswordEncoder();

        assertTrue(encoder.matches("123456", SEED_PASSWORD_HASH),
                "init.sql 中的 BCrypt 密文无法匹配 123456，请检查脚本中的密码哈希");
        assertFalse(encoder.matches("wrong-password", SEED_PASSWORD_HASH));
    }

    @Test
    @DisplayName("BCrypt 每次加密结果不同，但都能校验通过")
    void bcryptShouldBeSaltedAndVerifiable() {
        PasswordEncoder encoder = new BCryptPasswordEncoder();

        String first = encoder.encode("123456");
        String second = encoder.encode("123456");

        assertFalse(first.equals(second), "BCrypt 应使用随机盐，两次加密结果不应相同");
        assertTrue(encoder.matches("123456", first));
        assertTrue(encoder.matches("123456", second));
    }

    @Test
    @DisplayName("BusinessException 保留业务码与消息")
    void shouldCarryCodeInBusinessException() {
        BusinessException ex = new BusinessException(ResultCode.DATA_NOT_EXIST, "预约单不存在");

        assertEquals(6002, ex.getCode());
        assertEquals("预约单不存在", ex.getMessage());
    }
}
