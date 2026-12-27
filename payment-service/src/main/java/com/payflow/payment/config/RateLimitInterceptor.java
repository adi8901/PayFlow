package com.payflow.payment.config;

import com.payflow.payment.service.RedisRateLimiterService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RedisRateLimiterService rateLimiterService;
    private final RateLimitProperties properties;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!properties.isEnabled()) {
            return true;
        }

        String method = request.getMethod();
        boolean isWriteOperation = "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);

        int maxRequests = isWriteOperation ? properties.getWriteMaxRequests() : properties.getReadMaxRequests();
        String bucket = isWriteOperation ? "write" : "read";
        String clientKey = resolveClientKey(request);
        String redisKey = "rate_limit:payments:" + bucket + ":" + clientKey;

        RedisRateLimiterService.RateLimitDecision decision = rateLimiterService.checkLimit(
                redisKey,
                maxRequests,
                Duration.ofSeconds(properties.getWindowSeconds()),
                properties.isFailOpen());

        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("timestamp", LocalDateTime.now().toString());
            body.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
            body.put("error", "RATE_LIMIT_EXCEEDED");
            body.put("message", "Too many requests. Please retry after " + decision.retryAfterSeconds() + " seconds.");
            body.put("path", request.getRequestURI());

            response.getWriter().write(jsonMapper.writeValueAsString(body));
            return false;
        }

        return true;
    }

    private String resolveClientKey(HttpServletRequest request) {
        String userId = request.getHeader("X-User-Id");
        if (userId != null && !userId.isBlank()) {
            return "user:" + userId.trim();
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return "ip:" + forwardedFor.split(",")[0].trim();
        }
        String remoteAddr = request.getRemoteAddr();
        return "ip:" + (remoteAddr != null ? remoteAddr : "unknown");
    }
}
