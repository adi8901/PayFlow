package com.payflow.fraud.service;

import com.payflow.fraud.dto.FraudCheckedEvent;
import com.payflow.fraud.dto.PaymentCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FraudCheckService {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @KafkaListener(topics = "payment.created", groupId = "fraud-service-group")
    public void handlePaymentCreatedEvent(PaymentCreatedEvent event) {
        log.info("Received payment.created event for paymentId: {}", event.getPaymentId());

        boolean isFraud = evaluateRisk(event.getAmount());
        String decision = isFraud ? "REJECTED" : "APPROVED";
        String reason = isFraud ? "Unusually large payment amount" : "Risk score low";

        FraudCheckedEvent fraudEvent = FraudCheckedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(event.getPaymentId())
                .decision(decision)
                .reason(reason)
                .build();

        log.info("Publishing fraud.checked event for paymentId: {} with decision: {}", event.getPaymentId(), decision);
        kafkaTemplate.send("fraud.checked", event.getPaymentId(), fraudEvent);
    }

    private boolean evaluateRisk(BigDecimal amount) {
        // Simple mock rule: Unusually large payment -> elevated risk
        return amount != null && amount.compareTo(new BigDecimal("10000")) > 0;
    }
}
