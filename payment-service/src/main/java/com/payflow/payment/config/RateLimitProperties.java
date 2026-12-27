package com.payflow.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "payflow.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;
    private boolean failOpen = true;
    private int writeMaxRequests = 10;
    private int readMaxRequests = 60;
    private int windowSeconds = 60;
}
