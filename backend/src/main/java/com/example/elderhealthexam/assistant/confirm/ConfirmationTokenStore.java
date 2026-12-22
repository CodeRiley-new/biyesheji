package com.example.elderhealthexam.assistant.confirm;

import java.time.Duration;

/**
 * 确认令牌存储抽象。
 * <p>默认实现基于 Redis；单元测试可替换为内存测试替身。</p>
 */
public interface ConfirmationTokenStore {

    /**
     * 写入令牌并设置过期时间。
     */
    void store(String key, String value, Duration ttl);

    /**
     * 原子地取出并删除令牌（GETDEL 语义）。
     *
     * @return 令牌内容；不存在或已过期返回 null
     */
    String take(String key);
}
