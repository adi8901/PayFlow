package com.payflow.notification.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class DeadLetterConsumer {

    @KafkaListener(topics = "payment.completed.DLT", groupId = "notification-service-dlt-group")
    public void handlePaymentCompletedDlt(
            Object failedMessage,
            @Header(value = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String errorMessage,
            @Header(value = KafkaHeaders.ORIGINAL_TOPIC, required = false) String originalTopic) {
        log.error("DLT received failed message from topic {}: payload={}, error={}",
                originalTopic, failedMessage, errorMessage);
    }
}
