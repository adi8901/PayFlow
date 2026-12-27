package com.payflow.payment.service;

import com.payflow.payment.config.RedisCacheConfig;
import com.payflow.payment.dto.FraudCheckedEvent;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FraudEventConsumerTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private KafkaProducerService kafkaProducerService;

    @Mock
    private CacheManager cacheManager;

    @Mock
    private Cache cache;

    @Mock
    private PaymentAuditService paymentAuditService;

    @InjectMocks
    private FraudEventConsumer consumer;

    @Test
    void shouldUpdateStatusEvictCacheAndAuditOnFraudApproval() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.PROCESSING)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(cacheManager.getCache(RedisCacheConfig.PAYMENTS_CACHE)).thenReturn(cache);

        FraudCheckedEvent event = FraudCheckedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(paymentId.toString())
                .decision("APPROVED")
                .reason("Risk score low")
                .build();

        consumer.consumeFraudCheckedEvent(event);

        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        verify(paymentRepository).save(payment);
        verify(cache).evict(paymentId);
        verify(paymentAuditService).record(
                eq(paymentId),
                eq("FRAUD_APPROVED"),
                eq(PaymentStatus.PROCESSING),
                eq(PaymentStatus.APPROVED),
                eq("fraud-service"),
                eq("Risk score low"));
        verify(kafkaProducerService).publishPaymentCompletedEvent(any());
    }

    @Test
    void shouldThrowIllegalArgumentExceptionForMalformedPaymentIdSoErrorHandlerRoutesToDlt() {
        FraudCheckedEvent event = FraudCheckedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId("not-a-valid-uuid")
                .decision("APPROVED")
                .build();

        assertThrows(IllegalArgumentException.class, () -> consumer.consumeFraudCheckedEvent(event));
        verifyNoInteractions(paymentRepository, kafkaProducerService, paymentAuditService);
    }

    @Test
    void shouldAcceptInitiatedPaymentOnFraudDecision() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.INITIATED)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(cacheManager.getCache(RedisCacheConfig.PAYMENTS_CACHE)).thenReturn(cache);

        FraudCheckedEvent event = FraudCheckedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(paymentId.toString())
                .decision("REJECTED")
                .reason("Unusually large payment amount")
                .build();

        consumer.consumeFraudCheckedEvent(event);

        assertEquals(PaymentStatus.REJECTED, payment.getStatus());
        verify(paymentRepository).save(payment);
        verify(cache).evict(paymentId);
        verify(paymentAuditService).record(
                eq(paymentId),
                eq("FRAUD_REJECTED"),
                eq(PaymentStatus.INITIATED),
                eq(PaymentStatus.REJECTED),
                eq("fraud-service"),
                eq("Unusually large payment amount"));
    }
}
