package com.payflow.payment.service;

import com.payflow.payment.config.RedisCacheConfig;
import com.payflow.payment.dto.FraudCheckedEvent;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FraudEventConsumer {

    private final PaymentRepository paymentRepository;
    private final KafkaProducerService kafkaProducerService;
    private final CacheManager cacheManager;
    private final PaymentAuditService paymentAuditService;

    @KafkaListener(topics = "fraud.checked", groupId = "payment-service-group")
    @Transactional
    public void consumeFraudCheckedEvent(FraudCheckedEvent event) {
        log.info("Received fraud.checked event for paymentId: {} with decision: {}", event.getPaymentId(), event.getDecision());

        try {
            UUID paymentId = UUID.fromString(event.getPaymentId());
            Optional<Payment> paymentOpt = paymentRepository.findById(paymentId);
            
            if (paymentOpt.isPresent()) {
                Payment payment = paymentOpt.get();
                if (payment.getStatus() == PaymentStatus.INITIATED
                        || payment.getStatus() == PaymentStatus.PROCESSING) {
                    PaymentStatus previousStatus = payment.getStatus();
                    if ("APPROVED".equals(event.getDecision())) {
                        payment.setStatus(PaymentStatus.APPROVED);
                    } else if ("REJECTED".equals(event.getDecision())) {
                        payment.setStatus(PaymentStatus.REJECTED);
                    }
                    paymentRepository.save(payment);
                    evictPaymentCache(paymentId);
                    paymentAuditService.record(
                            paymentId,
                            "FRAUD_" + payment.getStatus().name(),
                            previousStatus,
                            payment.getStatus(),
                            "fraud-service",
                            event.getReason());
                    log.info("Updated payment {} to status {} and evicted cache", paymentId, payment.getStatus());
                    
                    com.payflow.payment.dto.PaymentCompletedEvent completedEvent = com.payflow.payment.dto.PaymentCompletedEvent.builder()
                            .eventId(UUID.randomUUID().toString())
                            .paymentId(paymentId.toString())
                            .status(payment.getStatus().name())
                            .build();
                    kafkaProducerService.publishPaymentCompletedEvent(completedEvent);
                    
                } else {
                    log.warn("Payment {} is not in INITIATED/PROCESSING state (current state: {})", paymentId, payment.getStatus());
                }
            } else {
                log.error("Payment not found for id: {}", paymentId);
            }
        } catch (IllegalArgumentException e) {
            log.error("Invalid paymentId format: {} - routing to DLT", event.getPaymentId());
            throw e;
        }
    }

    @KafkaListener(topics = "fraud.checked.DLT", groupId = "payment-service-dlt-group")
    public void consumeFraudCheckedDlt(
            Object failedMessage,
            @Header(value = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String errorMessage,
            @Header(value = KafkaHeaders.ORIGINAL_TOPIC, required = false) String originalTopic) {
        log.error("DLT received failed message from topic {}: payload={}, error={}",
                originalTopic, failedMessage, errorMessage);
    }

    private void evictPaymentCache(UUID paymentId) {
        Cache cache = cacheManager.getCache(RedisCacheConfig.PAYMENTS_CACHE);
        if (cache != null) {
            cache.evict(paymentId);
        }
    }
}
