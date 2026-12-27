package com.payflow.fraud.service;

import com.payflow.fraud.dto.FraudCheckedEvent;
import com.payflow.fraud.dto.PaymentCreatedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FraudCheckServiceTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private FraudCheckService fraudCheckService;

    @Test
    void shouldApproveLowRiskPaymentAndPublishFraudCheckedEvent() {
        String paymentId = UUID.randomUUID().toString();
        PaymentCreatedEvent event = PaymentCreatedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(paymentId)
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .eventType("PAYMENT_CREATED")
                .build();

        fraudCheckService.handlePaymentCreatedEvent(event);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq("fraud.checked"), eq(paymentId), captor.capture());

        FraudCheckedEvent published = assertInstanceOf(FraudCheckedEvent.class, captor.getValue());
        assertEquals(paymentId, published.getPaymentId());
        assertEquals("APPROVED", published.getDecision());
    }

    @Test
    void shouldRejectHighValuePaymentAndPublishFraudCheckedEvent() {
        String paymentId = UUID.randomUUID().toString();
        PaymentCreatedEvent event = PaymentCreatedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(paymentId)
                .amount(new BigDecimal("25000.00"))
                .currency("INR")
                .eventType("PAYMENT_CREATED")
                .build();

        fraudCheckService.handlePaymentCreatedEvent(event);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq("fraud.checked"), eq(paymentId), captor.capture());

        FraudCheckedEvent published = assertInstanceOf(FraudCheckedEvent.class, captor.getValue());
        assertEquals(paymentId, published.getPaymentId());
        assertEquals("REJECTED", published.getDecision());
    }
}
