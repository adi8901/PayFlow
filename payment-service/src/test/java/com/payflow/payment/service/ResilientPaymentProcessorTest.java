package com.payflow.payment.service;

import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.ProcessorUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ResilientPaymentProcessorTest {

    private Payment samplePayment() {
        return Payment.builder()
                .id(UUID.randomUUID())
                .paymentReference("PAY-RES001")
                .amount(new BigDecimal("1000.00"))
                .currency("INR")
                .status(PaymentStatus.INITIATED)
                .build();
    }

    @Test
    void shouldOpenCircuitAfterFailureThresholdAndRecoverViaHalfOpen() throws Exception {
        AtomicBoolean shouldFail = new AtomicBoolean(true);
        AtomicInteger invocations = new AtomicInteger();

        PaymentProcessor flakyDelegate = payment -> {
            invocations.incrementAndGet();
            if (shouldFail.get()) {
                throw new RuntimeException("Gateway 500");
            }
            return true;
        };

        CircuitBreakerConfig cbConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .minimumNumberOfCalls(2)
                .slidingWindowSize(2)
                .waitDurationInOpenState(Duration.ofMillis(120))
                .permittedNumberOfCallsInHalfOpenState(1)
                .automaticTransitionFromOpenToHalfOpenEnabled(false)
                .build();
        CircuitBreaker cb = CircuitBreaker.of("testGateway", cbConfig);
        TimeLimiter tl = TimeLimiter.of(TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(2))
                .build());

        ResilientPaymentProcessor processor = new ResilientPaymentProcessor(flakyDelegate, cb, tl);
        try {
            // 2 consecutive failures trip the circuit OPEN
            assertThrows(ProcessorUnavailableException.class, () -> processor.process(samplePayment()));
            assertThrows(ProcessorUnavailableException.class, () -> processor.process(samplePayment()));
            assertEquals(CircuitBreaker.State.OPEN, cb.getState());
            assertEquals(2, invocations.get());

            // While OPEN, fallback fails fast without calling delegate
            assertThrows(ProcessorUnavailableException.class, () -> processor.process(samplePayment()));
            assertEquals(2, invocations.get());

            // Wait for open duration and recover through HALF_OPEN -> CLOSED
            Thread.sleep(150);
            shouldFail.set(false);
            assertTrue(processor.process(samplePayment()));
            assertEquals(CircuitBreaker.State.CLOSED, cb.getState());
            assertEquals(3, invocations.get());
        } finally {
            processor.shutdown();
        }
    }

    @Test
    void shouldTriggerFallbackOnTimeout() {
        PaymentProcessor slowDelegate = payment -> {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return true;
        };

        CircuitBreaker cb = CircuitBreaker.ofDefaults("timeoutTest");
        TimeLimiter tl = TimeLimiter.of(TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofMillis(80))
                .cancelRunningFuture(true)
                .build());

        ResilientPaymentProcessor processor = new ResilientPaymentProcessor(slowDelegate, cb, tl);
        try {
            ProcessorUnavailableException ex = assertThrows(
                    ProcessorUnavailableException.class,
                    () -> processor.process(samplePayment()));
            assertTrue(ex.getMessage().toLowerCase().contains("timed out"));
        } finally {
            processor.shutdown();
        }
    }
}
