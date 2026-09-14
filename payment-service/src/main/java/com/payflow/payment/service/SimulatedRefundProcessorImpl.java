package com.payflow.payment.service;

import com.payflow.payment.entity.Refund;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Slf4j
public class SimulatedRefundProcessorImpl implements RefundProcessor {

    @Override
    public boolean process(Refund refund) {
        log.info("Simulating refund processing for refund reference: {}", refund.getRefundReference());
        
        // Simulate a business rule: refunds above 50,000 fail due to "limits", others succeed.
        if (refund.getAmount().compareTo(new BigDecimal("50000")) > 0) {
            log.warn("Refund {} failed simulation (amount exceeds limits).", refund.getRefundReference());
            return false;
        }

        log.info("Refund {} succeeded simulation.", refund.getRefundReference());
        return true;
    }
}
