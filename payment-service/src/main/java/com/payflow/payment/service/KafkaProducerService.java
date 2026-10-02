package com.payflow.payment.service;

import com.payflow.payment.dto.PaymentCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaProducerService {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishPaymentCreatedEvent(PaymentCreatedEvent event) {
        log.info("Publishing payment.created event for paymentId: {}", event.getPaymentId());
        kafkaTemplate.send("payment.created", event.getPaymentId(), event);
    }

    public void publishPaymentCompletedEvent(com.payflow.payment.dto.PaymentCompletedEvent event) {
        log.info("Publishing payment.completed event for paymentId: {} with status: {}", event.getPaymentId(), event.getStatus());
        kafkaTemplate.send("payment.completed", event.getPaymentId(), event);
    }
}
