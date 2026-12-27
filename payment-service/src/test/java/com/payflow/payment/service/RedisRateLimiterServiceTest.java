package com.payflow.payment.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisRateLimiterServiceTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @InjectMocks
    private RedisRateLimiterService rateLimiterService;

    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowRequestWithinRateLimit() {
        when(stringRedisTemplate.execute(any(RedisScript.class), eq(List.of("k1")), eq("60000")))
                .thenReturn(List.of(3L, 45000L));

        RedisRateLimiterService.RateLimitDecision decision =
                rateLimiterService.checkLimit("k1", 10, Duration.ofSeconds(60), true);

        assertTrue(decision.allowed());
        assertEquals(10, decision.limit());
        assertEquals(7L, decision.remaining());
        assertEquals(45L, decision.retryAfterSeconds());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectRequestWhenLimitExceeded() {
        when(stringRedisTemplate.execute(any(RedisScript.class), eq(List.of("k1")), eq("60000")))
                .thenReturn(List.of(11L, 12500L));

        RedisRateLimiterService.RateLimitDecision decision =
                rateLimiterService.checkLimit("k1", 10, Duration.ofSeconds(60), true);

        assertFalse(decision.allowed());
        assertEquals(10, decision.limit());
        assertEquals(0L, decision.remaining());
        assertEquals(13L, decision.retryAfterSeconds());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldFailOpenWhenRedisIsUnavailable() {
        when(stringRedisTemplate.execute(any(RedisScript.class), eq(List.of("k1")), eq("60000")))
                .thenThrow(new RedisConnectionFailureException("Redis down"));

        RedisRateLimiterService.RateLimitDecision decision =
                rateLimiterService.checkLimit("k1", 10, Duration.ofSeconds(60), true);

        assertTrue(decision.allowed());
        assertEquals(10, decision.remaining());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldFailClosedWhenConfiguredAndRedisIsUnavailable() {
        when(stringRedisTemplate.execute(any(RedisScript.class), eq(List.of("k1")), eq("60000")))
                .thenThrow(new RedisConnectionFailureException("Redis down"));

        RedisRateLimiterService.RateLimitDecision decision =
                rateLimiterService.checkLimit("k1", 10, Duration.ofSeconds(60), false);

        assertFalse(decision.allowed());
        assertEquals(0L, decision.remaining());
        assertEquals(60L, decision.retryAfterSeconds());
    }
}
