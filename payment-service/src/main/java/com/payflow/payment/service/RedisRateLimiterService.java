package com.payflow.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RedisRateLimiterService {

    private static final String FIXED_WINDOW_LUA = """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            return {current, ttl}
            """;

    private static final DefaultRedisScript<List> RATE_LIMIT_SCRIPT = createScript();

    private final StringRedisTemplate stringRedisTemplate;

    private static DefaultRedisScript<List> createScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setScriptText(FIXED_WINDOW_LUA);
        script.setResultType(List.class);
        return script;
    }

    public RateLimitDecision checkLimit(String key, int maxRequests, Duration window, boolean failOpen) {
        long windowMillis = window.toMillis();
        try {
            List<?> result = stringRedisTemplate.execute(
                    RATE_LIMIT_SCRIPT,
                    List.of(key),
                    String.valueOf(windowMillis));

            if (result == null || result.size() < 2) {
                return handleUnavailable(key, maxRequests, window, failOpen, "Empty response from Redis rate limiter");
            }

            long currentCount = toLong(result.get(0));
            long ttlMillis = Math.max(toLong(result.get(1)), 0L);
            long retryAfterSeconds = ttlMillis > 0 ? Math.max((long) Math.ceil(ttlMillis / 1000.0), 1L) : window.toSeconds();
            boolean allowed = currentCount <= maxRequests;
            long remaining = Math.max(maxRequests - currentCount, 0L);

            return new RateLimitDecision(allowed, maxRequests, remaining, retryAfterSeconds);
        } catch (Exception ex) {
            return handleUnavailable(key, maxRequests, window, failOpen, ex.getMessage());
        }
    }

    private RateLimitDecision handleUnavailable(
            String key,
            int maxRequests,
            Duration window,
            boolean failOpen,
            String reason) {
        if (failOpen) {
            log.warn("Redis rate limiter unavailable for key {} ({}); failing open", key, reason);
            return new RateLimitDecision(true, maxRequests, maxRequests, 0L);
        }
        log.error("Redis rate limiter unavailable for key {} ({}); failing closed", key, reason);
        return new RateLimitDecision(false, maxRequests, 0L, window.toSeconds());
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    public record RateLimitDecision(boolean allowed, int limit, long remaining, long retryAfterSeconds) {
    }
}
