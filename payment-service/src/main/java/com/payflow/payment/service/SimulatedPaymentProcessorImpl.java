package com.payflow.payment.service;

import com.payflow.payment.entity.Payment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Slf4j
public class SimulatedPaymentProcessorImpl implements PaymentProcessor {

    @Override
    public boolean process(Payment payment) {
        log.info("Simulating payment processing for payment reference: {}", payment.getPaymentReference());
        
        // Simulate a simple business rule: payments above 100,000 fail due to "limits", others succeed.
        // This makes it deterministic for testing.
        if (payment.getAmount().compareTo(new BigDecimal("100000")) > 0) {
            log.warn("Payment {} failed simulation (amount exceeds limits).", payment.getPaymentReference());
            return false;
        }

        log.info("Payment {} succeeded simulation.", payment.getPaymentReference());
        return true;
    }
}
