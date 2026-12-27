package com.payflow.payment.service;

import com.payflow.payment.entity.Payment;
import com.payflow.payment.exception.ProcessorUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.timelimiter.TimeLimiter;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

@Service
@Primary
@Slf4j
public class ResilientPaymentProcessor implements PaymentProcessor {

    private final PaymentProcessor delegate;
    private final CircuitBreaker circuitBreaker;
    private final TimeLimiter timeLimiter;
    private final ExecutorService executorService;

    public ResilientPaymentProcessor(
            @Qualifier("simulatedPaymentProcessorImpl") PaymentProcessor delegate,
            CircuitBreaker paymentGatewayCircuitBreaker,
            TimeLimiter paymentGatewayTimeLimiter) {
        this.delegate = delegate;
        this.circuitBreaker = paymentGatewayCircuitBreaker;
        this.timeLimiter = paymentGatewayTimeLimiter;
        this.executorService = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "payment-gateway-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public boolean process(Payment payment) {
        Supplier<CompletableFuture<Boolean>> futureSupplier =
                () -> CompletableFuture.supplyAsync(() -> delegate.process(payment), executorService);

        Callable<Boolean> timedCall = TimeLimiter.decorateFutureSupplier(timeLimiter, futureSupplier);
        Callable<Boolean> protectedCall = CircuitBreaker.decorateCallable(circuitBreaker, timedCall);

        try {
            return protectedCall.call();
        } catch (CallNotPermittedException ex) {
            log.error("Fallback triggered for payment {} because circuit breaker '{}' is OPEN",
                    payment.getId(), circuitBreaker.getName());
            throw new ProcessorUnavailableException(
                    "Payment gateway is temporarily unavailable (circuit open). Please retry shortly.", ex);
        } catch (TimeoutException ex) {
            log.error("Fallback triggered for payment {} due to payment gateway timeout", payment.getId());
            throw new ProcessorUnavailableException(
                    "Payment gateway request timed out. Please retry shortly.", ex);
        } catch (Exception ex) {
            log.error("Fallback triggered for payment {} due to payment gateway failure: {}",
                    payment.getId(), ex.getMessage());
            throw new ProcessorUnavailableException(
                    "Payment gateway is temporarily unavailable. Please retry shortly.", ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        executorService.shutdownNow();
    }
}
