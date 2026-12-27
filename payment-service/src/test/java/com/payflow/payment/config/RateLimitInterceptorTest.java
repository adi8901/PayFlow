package com.payflow.payment.config;

import com.payflow.payment.service.RedisRateLimiterService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitInterceptorTest {

    @Mock
    private RedisRateLimiterService rateLimiterService;

    @Test
    void shouldReturn429WhenWriteLimitExceeded() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setWriteMaxRequests(2);
        properties.setWindowSeconds(60);
        RateLimitInterceptor interceptor = new RateLimitInterceptor(rateLimiterService, properties);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/payments");
        request.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(rateLimiterService.checkLimit(
                eq("rate_limit:payments:write:ip:10.0.0.5"),
                eq(2),
                eq(Duration.ofSeconds(60)),
                eq(true)))
                .thenReturn(new RedisRateLimiterService.RateLimitDecision(false, 2, 0L, 42L));

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(429, response.getStatus());
        assertEquals("2", response.getHeader("X-RateLimit-Limit"));
        assertEquals("0", response.getHeader("X-RateLimit-Remaining"));
        assertEquals("42", response.getHeader("Retry-After"));
        assertTrue(response.getContentAsString().contains("RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void shouldAllowReadRequestAndUseUserIdHeaderWhenPresent() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setReadMaxRequests(60);
        properties.setWindowSeconds(60);
        RateLimitInterceptor interceptor = new RateLimitInterceptor(rateLimiterService, properties);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/payments");
        request.addHeader("X-User-Id", "cust-42");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(rateLimiterService.checkLimit(
                eq("rate_limit:payments:read:user:cust-42"),
                eq(60),
                eq(Duration.ofSeconds(60)),
                eq(true)))
                .thenReturn(new RedisRateLimiterService.RateLimitDecision(true, 60, 59L, 60L));

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertTrue(allowed);
        assertEquals("60", response.getHeader("X-RateLimit-Limit"));
        assertEquals("59", response.getHeader("X-RateLimit-Remaining"));
    }
}
