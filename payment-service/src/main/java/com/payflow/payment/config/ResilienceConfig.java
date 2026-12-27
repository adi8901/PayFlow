package com.payflow.payment.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@Slf4j
public class ResilienceConfig {

    public static final String PAYMENT_GATEWAY_CB = "paymentGateway";

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry(ResilienceProperties properties) {
        ResilienceProperties.CircuitBreakerSettings settings = properties.getCircuitBreaker();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(settings.getFailureRateThreshold())
                .minimumNumberOfCalls(settings.getMinimumNumberOfCalls())
                .slidingWindowSize(settings.getSlidingWindowSize())
                .waitDurationInOpenState(Duration.ofSeconds(settings.getWaitDurationOpenSeconds()))
                .permittedNumberOfCallsInHalfOpenState(settings.getPermittedCallsHalfOpen())
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .build();
        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    public CircuitBreaker paymentGatewayCircuitBreaker(CircuitBreakerRegistry registry) {
        CircuitBreaker circuitBreaker = registry.circuitBreaker(PAYMENT_GATEWAY_CB);
        circuitBreaker.getEventPublisher()
                .onStateTransition(event -> log.warn("CircuitBreaker '{}' state transition: {}",
                        event.getCircuitBreakerName(), event.getStateTransition()));
        return circuitBreaker;
    }

    @Bean
    public TimeLimiterRegistry timeLimiterRegistry(ResilienceProperties properties) {
        TimeLimiterConfig config = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(properties.getTimeoutSeconds()))
                .cancelRunningFuture(true)
                .build();
        return TimeLimiterRegistry.of(config);
    }

    @Bean
    public TimeLimiter paymentGatewayTimeLimiter(TimeLimiterRegistry registry) {
        return registry.timeLimiter(PAYMENT_GATEWAY_CB);
    }
}
