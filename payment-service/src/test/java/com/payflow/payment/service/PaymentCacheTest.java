package com.payflow.payment.service;

import com.payflow.payment.config.RedisCacheConfig;
import com.payflow.payment.dto.FraudCheckedEvent;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(PaymentCacheTest.TestCacheConfig.class)
class PaymentCacheTest {

    @Configuration
    @EnableCaching
    static class TestCacheConfig {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager(RedisCacheConfig.PAYMENTS_CACHE);
        }

        @Bean
        PaymentRepository paymentRepository() {
            return mock(PaymentRepository.class);
        }

        @Bean
        PaymentProcessor paymentProcessor() {
            return mock(PaymentProcessor.class);
        }

        @Bean
        KafkaProducerService kafkaProducerService() {
            return mock(KafkaProducerService.class);
        }

        @Bean
        PaymentAuditService paymentAuditService() {
            return mock(PaymentAuditService.class);
        }

        @Bean
        PaymentService paymentService(
                PaymentRepository paymentRepository,
                PaymentProcessor paymentProcessor,
                KafkaProducerService kafkaProducerService,
                PaymentAuditService paymentAuditService) {
            return new PaymentServiceImpl(paymentRepository, paymentProcessor, kafkaProducerService, paymentAuditService);
        }

        @Bean
        FraudEventConsumer fraudEventConsumer(
                PaymentRepository paymentRepository,
                KafkaProducerService kafkaProducerService,
                CacheManager cacheManager,
                PaymentAuditService paymentAuditService) {
            return new FraudEventConsumer(paymentRepository, kafkaProducerService, cacheManager, paymentAuditService);
        }
    }

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private FraudEventConsumer fraudEventConsumer;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentProcessor paymentProcessor;

    @Autowired
    private KafkaProducerService kafkaProducerService;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void setUp() {
        reset(paymentRepository, paymentProcessor, kafkaProducerService);
        var cache = cacheManager.getCache(RedisCacheConfig.PAYMENTS_CACHE);
        if (cache != null) {
            cache.clear();
        }
    }

    @Test
    void shouldReturnCachedPaymentOnSecondLookup() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .paymentReference("PAY-CACHE001")
                .amount(new BigDecimal("2500.00"))
                .currency("INR")
                .status(PaymentStatus.PROCESSING)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        PaymentResponse first = paymentService.getPayment(paymentId);
        PaymentResponse second = paymentService.getPayment(paymentId);

        assertEquals(first, second);
        assertEquals(PaymentStatus.PROCESSING, second.getStatus());
        verify(paymentRepository, times(1)).findById(paymentId);
    }

    @Test
    void shouldEvictCacheWhenPaymentIsProcessed() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .paymentReference("PAY-CACHE002")
                .amount(new BigDecimal("1000.00"))
                .currency("USD")
                .status(PaymentStatus.INITIATED)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(paymentProcessor.process(any(Payment.class))).thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Warm cache
        PaymentResponse initial = paymentService.getPayment(paymentId);
        assertEquals(PaymentStatus.INITIATED, initial.getStatus());

        // 2. Process payment -> transitions to SUCCESS and evicts cache
        paymentService.processPayment(paymentId);

        // 3. Next lookup should hit repository again and see updated status
        PaymentResponse afterProcess = paymentService.getPayment(paymentId);
        assertEquals(PaymentStatus.SUCCESS, afterProcess.getStatus());
        verify(paymentRepository, times(3)).findById(paymentId);
    }

    @Test
    void shouldEvictCacheWhenFraudDecisionUpdatesPaymentStatus() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .paymentReference("PAY-CACHE003")
                .amount(new BigDecimal("500.00"))
                .currency("INR")
                .status(PaymentStatus.PROCESSING)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Warm cache with PROCESSING status
        assertEquals(PaymentStatus.PROCESSING, paymentService.getPayment(paymentId).getStatus());
        assertNotNull(cacheManager.getCache(RedisCacheConfig.PAYMENTS_CACHE).get(paymentId));

        // 2. Consume fraud approval event -> updates to APPROVED and evicts cache
        FraudCheckedEvent event = FraudCheckedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(paymentId.toString())
                .decision("APPROVED")
                .reason("Risk score low")
                .build();
        fraudEventConsumer.consumeFraudCheckedEvent(event);

        // 3. Verify cache entry was evicted and next lookup reads APPROVED
        assertNull(cacheManager.getCache(RedisCacheConfig.PAYMENTS_CACHE).get(paymentId));
        PaymentResponse afterFraud = paymentService.getPayment(paymentId);
        assertEquals(PaymentStatus.APPROVED, afterFraud.getStatus());
        verify(paymentRepository, times(3)).findById(paymentId);
    }

    @Test
    void shouldSerializeAndDeserializePaymentResponseWithRedisJsonSerializer() {
        JacksonJsonRedisSerializer<PaymentResponse> serializer =
                new JacksonJsonRedisSerializer<>(PaymentResponse.class);

        UUID paymentId = UUID.randomUUID();
        PaymentResponse original = PaymentResponse.builder()
                .paymentId(paymentId)
                .paymentReference("PAY-JSON001")
                .amount(new BigDecimal("1999.95"))
                .currency("INR")
                .status(PaymentStatus.APPROVED)
                .build();

        byte[] bytes = serializer.serialize(original);
        assertNotNull(bytes);

        PaymentResponse restored = serializer.deserialize(bytes);
        assertNotNull(restored);
        assertEquals(original, restored);
    }
}
