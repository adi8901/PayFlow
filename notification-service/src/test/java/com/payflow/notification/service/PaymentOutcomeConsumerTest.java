package com.payflow.notification.service;

import com.payflow.notification.dto.PaymentCompletedEvent;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class PaymentOutcomeConsumerTest {

    private final PaymentOutcomeConsumer consumer = new PaymentOutcomeConsumer();

    @Test
    void shouldProcessApprovedRejectedAndOtherStatuses() {
        assertDoesNotThrow(() -> consumer.consumePaymentCompletedEvent(
                PaymentCompletedEvent.builder()
                        .eventId(UUID.randomUUID().toString())
                        .paymentId(UUID.randomUUID().toString())
                        .status("APPROVED")
                        .build()));

        assertDoesNotThrow(() -> consumer.consumePaymentCompletedEvent(
                PaymentCompletedEvent.builder()
                        .eventId(UUID.randomUUID().toString())
                        .paymentId(UUID.randomUUID().toString())
                        .status("REJECTED")
                        .build()));

        assertDoesNotThrow(() -> consumer.consumePaymentCompletedEvent(
                PaymentCompletedEvent.builder()
                        .eventId(UUID.randomUUID().toString())
                        .paymentId(UUID.randomUUID().toString())
                        .status("FAILED")
                        .build()));
    }
}
