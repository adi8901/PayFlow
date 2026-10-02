package com.payflow.notification.service;

import com.payflow.notification.dto.PaymentCompletedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class PaymentOutcomeConsumer {

    @KafkaListener(topics = "payment.completed", groupId = "notification-service-group")
    public void consumePaymentCompletedEvent(PaymentCompletedEvent event) {
        log.info("Received payment.completed event for paymentId: {}", event.getPaymentId());
        
        if ("APPROVED".equals(event.getStatus())) {
            sendEmailNotification(event.getPaymentId(), "Your payment was successfully processed.");
        } else if ("REJECTED".equals(event.getStatus())) {
            sendEmailNotification(event.getPaymentId(), "Your payment was rejected due to failed risk checks.");
        } else {
            sendEmailNotification(event.getPaymentId(), "Your payment is in status: " + event.getStatus());
        }
    }

    private void sendEmailNotification(String paymentId, String message) {
        // Mocking email sending
        log.info("--------------------------------------------------");
        log.info("EMAIL NOTIFICATION SENT");
        log.info("To: Customer");
        log.info("Subject: Update on Payment {}", paymentId);
        log.info("Body: {}", message);
        log.info("--------------------------------------------------");
    }
}
