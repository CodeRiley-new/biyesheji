package com.example.elderhealthexam.utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 操作工具类。
 *
 * <p>所有方法都对异常做了兜底：Redis 不可用时返回失败/空值而不是让业务崩掉，
 * 方便在本地没有 Redis 的环境下先跑通框架。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisUtils {

    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * Redis 不可用时的哨兵返回值。
     * <p>与 {@code null}（key 不存在）区分开，避免把「Redis 故障」误判为「未登录」。</p>
     */
    public static final String UNAVAILABLE = "__REDIS_UNAVAILABLE__";

    /** 判断某个读操作结果是否表示 Redis 不可用 */
    public static boolean isUnavailable(Object value) {
        return UNAVAILABLE.equals(value);
    }

    // ==================== 通用 ====================

    /**
     * 设置缓存。
     */
    public boolean set(String key, Object value) {
        try {
            redisTemplate.opsForValue().set(key, value);
            return true;
        } catch (Exception e) {
            log.error("Redis set 失败, key={}", key, e);
            return false;
        }
    }

    /**
     * 设置缓存并指定过期时间。
     *
     * @param timeout 过期时间
     * @param unit    时间单位
     */
    public boolean set(String key, Object value, long timeout, TimeUnit unit) {
        try {
            redisTemplate.opsForValue().set(key, value, timeout, unit);
            return true;
        } catch (Exception e) {
            log.error("Redis set(expire) 失败, key={}", key, e);
            return false;
        }
    }

    /**
     * 获取缓存。
     *
     * <p><b>注意：</b>Redis 不可用时返回 {@link #UNAVAILABLE} 哨兵值而不是 {@code null}，
     * 便于调用方区分「Redis 挂了」与「key 本来就不存在」。二者语义完全不同：
     * 前者应降级放行，后者意味着登录态已失效、必须拒绝访问。</p>
     *
     * @return 缓存值；key 不存在返回 {@code null}；Redis 不可用返回 {@link #UNAVAILABLE}
     */
    public Object get(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.error("Redis get 失败, key={}", key, e);
            return UNAVAILABLE;
        }
    }

    /**
     * 获取缓存并转换为指定类型。
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> clazz) {
        Object value = get(key);
        if (value == null || UNAVAILABLE.equals(value)) {
            return null;
        }
        if (clazz.isInstance(value)) {
            return (T) value;
        }
        log.warn("Redis 值类型不匹配, key={}, expect={}, actual={}", key, clazz, value.getClass());
        return null;
    }

    /**
     * 删除单个 key。
     */
    public boolean delete(String key) {
        try {
            return Boolean.TRUE.equals(redisTemplate.delete(key));
        } catch (Exception e) {
            log.error("Redis delete 失败, key={}", key, e);
            return false;
        }
    }

    /**
     * 批量删除 key。
     */
    public long delete(Collection<String> keys) {
        try {
            Long count = redisTemplate.delete(keys);
            return count == null ? 0L : count;
        } catch (Exception e) {
            log.error("Redis 批量 delete 失败", e);
            return 0L;
        }
    }

    /**
     * 判断 key 是否存在。
     */
    public boolean hasKey(String key) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key));
        } catch (Exception e) {
            log.error("Redis hasKey 失败, key={}", key, e);
            return false;
        }
    }

    /**
     * 设置过期时间。
     */
    public boolean expire(String key, long timeout, TimeUnit unit) {
        try {
            return Boolean.TRUE.equals(redisTemplate.expire(key, timeout, unit));
        } catch (Exception e) {
            log.error("Redis expire 失败, key={}", key, e);
            return false;
        }
    }

    /**
     * 获取剩余过期时间（秒）。-1 永久，-2 不存在。
     */
    public long getExpire(String key) {
        try {
            Long expire = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            return expire == null ? -2L : expire;
        } catch (Exception e) {
            log.error("Redis getExpire 失败, key={}", key, e);
            return -2L;
        }
    }

    /**
     * 按前缀模糊查询 key 集合。
     */
    public Set<String> keys(String pattern) {
        try {
            return redisTemplate.keys(pattern);
        } catch (Exception e) {
            log.error("Redis keys 失败, pattern={}", pattern, e);
            return Set.of();
        }
    }

    // ==================== 自增 / 计数器 ====================

    /**
     * 自增 1 并返回自增后的值。
     */
    public long increment(String key) {
        try {
            Long value = redisTemplate.opsForValue().increment(key);
            return value == null ? 0L : value;
        } catch (Exception e) {
            log.error("Redis increment 失败, key={}", key, e);
            return 0L;
        }
    }

    /**
     * 按步长自增。
     */
    public long increment(String key, long delta) {
        try {
            Long value = redisTemplate.opsForValue().increment(key, delta);
            return value == null ? 0L : value;
        } catch (Exception e) {
            log.error("Redis increment 失败, key={}", key, e);
            return 0L;
        }
    }

    // ==================== List ====================

    /**
     * 获取 List 全部元素。
     */
    public List<Object> listGet(String key) {
        try {
            return redisTemplate.opsForList().range(key, 0, -1);
        } catch (Exception e) {
            log.error("Redis listGet 失败, key={}", key, e);
            return List.of();
        }
    }

    /**
     * 向 List 右侧追加元素。
     */
    public long listPush(String key, Object value) {
        try {
            Long size = redisTemplate.opsForList().rightPush(key, value);
            return size == null ? 0L : size;
        } catch (Exception e) {
            log.error("Redis listPush 失败, key={}", key, e);
            return 0L;
        }
    }

    // ==================== Hash ====================

    /**
     * 写入 Hash 字段。
     */
    public boolean hashSet(String key, String hashKey, Object value) {
        try {
            redisTemplate.opsForHash().put(key, hashKey, value);
            return true;
        } catch (Exception e) {
            log.error("Redis hashSet 失败, key={}, hashKey={}", key, hashKey, e);
            return false;
        }
    }

    /**
     * 读取 Hash 字段。
     */
    public Object hashGet(String key, String hashKey) {
        try {
            return redisTemplate.opsForHash().get(key, hashKey);
        } catch (Exception e) {
            log.error("Redis hashGet 失败, key={}, hashKey={}", key, hashKey, e);
            return null;
        }
    }

    /**
     * 删除 Hash 字段。
     */
    public boolean hashDelete(String key, Object... hashKeys) {
        try {
            Long count = redisTemplate.opsForHash().delete(key, hashKeys);
            return count != null && count > 0;
        } catch (Exception e) {
            log.error("Redis hashDelete 失败, key={}", key, e);
            return false;
        }
    }
}
