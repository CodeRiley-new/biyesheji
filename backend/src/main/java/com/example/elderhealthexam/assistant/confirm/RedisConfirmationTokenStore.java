package com.example.elderhealthexam.assistant.confirm;

import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;

/**
 * 基于 Redis 的确认令牌存储实现。
 *
 * <p>取出令牌使用 Lua 脚本完成「GET + DEL」，保证同一 confirmationId
 * 只能被成功消费一次（兼容不支持 GETDEL 的旧版本 Redis）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisConfirmationTokenStore implements ConfirmationTokenStore {

    private static final DefaultRedisScript<String> GET_AND_DELETE_SCRIPT = new DefaultRedisScript<>(
            "local v = redis.call('GET', KEYS[1]); "
                    + "if v then redis.call('DEL', KEYS[1]) end; return v",
            String.class);

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void store(String key, String value, Duration ttl) {
        try {
            stringRedisTemplate.opsForValue().set(key, value, ttl);
        } catch (Exception e) {
            log.error("写入确认令牌失败: {}", e.getClass().getSimpleName());
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "预约确认服务暂不可用，请稍后重试");
        }
    }

    @Override
    public String take(String key) {
        try {
            return stringRedisTemplate.execute(GET_AND_DELETE_SCRIPT, Collections.singletonList(key));
        } catch (Exception e) {
            log.error("读取确认令牌失败: {}", e.getClass().getSimpleName());
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "预约确认服务暂不可用，请稍后重试");
        }
    }
}
