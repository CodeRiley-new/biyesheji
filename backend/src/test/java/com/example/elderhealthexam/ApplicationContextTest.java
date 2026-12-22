package com.example.elderhealthexam;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 应用上下文加载测试。
 *
 * <p><b>注意：</b>本测试会真实加载 Spring 容器，需要 MySQL 与 Redis 可用
 * （或在测试配置中替换为嵌入式/模拟实现）。默认执行 {@code mvn test} 时会跳过，
 * 通过 {@code mvn test -Dtest=ApplicationContextTest} 单独运行以验证完整装配。</p>
 */
@SpringBootTest
class ApplicationContextTest {

    @Test
    void contextLoads() {
        // 容器能启动即视为通过
    }
}
