package com.payflow.payment.service;

import com.payflow.payment.config.RedisCacheConfig;
import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;
import com.payflow.payment.dto.PaymentCreatedEvent;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.InvalidPaymentStateException;
import com.payflow.payment.exception.PaymentNotFoundException;
import com.payflow.payment.exception.PaymentProcessingException;
import com.payflow.payment.repository.PaymentRepository;
import com.payflow.payment.repository.PaymentSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentProcessor paymentProcessor;
    private final KafkaProducerService kafkaProducerService;
    private final PaymentAuditService paymentAuditService;

    @Override
    @Transactional
    public PaymentResponse createPayment(CreatePaymentRequest request) {
        log.info("Creating payment for customer: {}", request.getCustomerId());
        
        String paymentReference = "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        
        Payment payment = Payment.builder()
                .paymentReference(paymentReference)
                .customerId(request.getCustomerId())
                .merchantId(request.getMerchantId())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .paymentMethod(request.getPaymentMethod())
                .status(PaymentStatus.PROCESSING)
                .build();

        Payment savedPayment = paymentRepository.save(payment);

        paymentAuditService.record(
                savedPayment.getId(),
                "PAYMENT_CREATED",
                null,
                savedPayment.getStatus(),
                "payment-service",
                "Payment created with reference " + savedPayment.getPaymentReference()
                        + " for amount " + savedPayment.getAmount() + " " + savedPayment.getCurrency());
        
        PaymentCreatedEvent event = PaymentCreatedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .paymentId(savedPayment.getId().toString())
                .amount(savedPayment.getAmount())
                .currency(savedPayment.getCurrency())
                .eventType("PAYMENT_CREATED")
                .build();
                
        kafkaProducerService.publishPaymentCreatedEvent(event);
        
        return mapToResponse(savedPayment);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = RedisCacheConfig.PAYMENTS_CACHE, key = "#paymentId")
    public PaymentResponse getPayment(UUID paymentId) {
        log.info("Cache miss - fetching payment from database with id: {}", paymentId);
        
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found with id: " + paymentId));
        
        return mapToResponse(payment);
    }

    @Override
    @Transactional
    @CacheEvict(value = RedisCacheConfig.PAYMENTS_CACHE, key = "#paymentId")
    public ProcessPaymentResponse processPayment(UUID paymentId) {
        log.info("Processing payment with id: {}", paymentId);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found with id: " + paymentId));

        if (payment.getStatus() != PaymentStatus.INITIATED) {
            log.error("Payment {} is in invalid state for processing: {}", paymentId, payment.getStatus());
            throw new InvalidPaymentStateException(
                    String.format("Payment cannot be processed because it is in %s state", payment.getStatus())
            );
        }

        PaymentStatus previousStatus = payment.getStatus();
        payment.setStatus(PaymentStatus.PROCESSING);
        
        boolean isSuccess = paymentProcessor.process(payment);
        
        if (isSuccess) {
            payment.setStatus(PaymentStatus.SUCCESS);
        } else {
            payment.setStatus(PaymentStatus.FAILED);
        }

        paymentRepository.save(payment);

        paymentAuditService.record(
                payment.getId(),
                isSuccess ? "PAYMENT_PROCESSED_SUCCESS" : "PAYMENT_PROCESSED_FAILED",
                previousStatus,
                payment.getStatus(),
                "payment-service",
                isSuccess ? "Payment processed successfully" : "Payment processing failed");

        String message = isSuccess ? "Payment processed successfully" : "Payment processing failed";
        return ProcessPaymentResponse.builder()
                .paymentId(payment.getId())
                .status(payment.getStatus())
                .message(message)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> searchPayments(Long customerId, Long merchantId, PaymentStatus status, String currency, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable) {
        Specification<Payment> spec = PaymentSpecification.filterBy(customerId, merchantId, status, currency, startDate, endDate);
        return paymentRepository.findAll(spec, pageable).map(this::mapToResponse);
    }

    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
                .paymentId(payment.getId())
                .paymentReference(payment.getPaymentReference())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .status(payment.getStatus())
                .build();
    }
}
