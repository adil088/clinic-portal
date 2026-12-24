package com.medconnect.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/** Fixed-window counters in Redis, shared by all app instances. */
@Component
@RequiredArgsConstructor
public class RateLimiter {
    private static final RedisScript<Long> INCREMENT = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);

    private static final RedisScript<Long> UNDO = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then return redis.call('DECR', KEYS[1]) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    /** Counts one hit and returns the total in the current window. */
    public long hit(String key, Duration window) {
        return redis.execute(INCREMENT, List.of("rate:" + key), String.valueOf(window.toMillis()));
    }

    /** Takes one hit back, for example when the counted attempt turned out to be fine. */
    public void undo(String key) {
        redis.execute(UNDO, List.of("rate:" + key));
    }

    public void reset(String key) {
        redis.delete("rate:" + key);
    }
}
