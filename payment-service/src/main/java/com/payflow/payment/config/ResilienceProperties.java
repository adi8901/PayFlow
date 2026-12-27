package com.payflow.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "payflow.resilience")
public class ResilienceProperties {

    private CircuitBreakerSettings circuitBreaker = new CircuitBreakerSettings();
    private long timeoutSeconds = 3;

    @Data
    public static class CircuitBreakerSettings {
        private float failureRateThreshold = 50.0f;
        private int minimumNumberOfCalls = 5;
        private int slidingWindowSize = 10;
        private long waitDurationOpenSeconds = 15;
        private int permittedCallsHalfOpen = 2;
    }
}
