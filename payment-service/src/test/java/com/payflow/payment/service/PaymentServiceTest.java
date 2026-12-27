package com.payflow.payment.service;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.InvalidPaymentStateException;
import com.payflow.payment.exception.PaymentNotFoundException;
import com.payflow.payment.exception.PaymentNotFoundException;
import com.payflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentProcessor paymentProcessor;

    @Mock
    private KafkaProducerService kafkaProducerService;

    @Mock
    private PaymentAuditService paymentAuditService;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    @Test
    void shouldCreatePayment() {
        // Arrange
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .customerId(101L)
                .merchantId(5001L)
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .paymentMethod("CARD")
                .build();

        UUID generatedId = UUID.randomUUID();
        Payment savedPayment = Payment.builder()
                .id(generatedId)
                .paymentReference("PAY-12345678")
                .customerId(101L)
                .merchantId(5001L)
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .paymentMethod("CARD")
                .status(PaymentStatus.INITIATED)
                .build();

        when(paymentRepository.save(any(Payment.class))).thenReturn(savedPayment);

        // Act
        PaymentResponse response = paymentService.createPayment(request);

        // Assert
        assertNotNull(response);
        assertEquals(generatedId, response.getPaymentId());
        assertEquals("PAY-12345678", response.getPaymentReference());
        assertEquals(new BigDecimal("5000.00"), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals(PaymentStatus.INITIATED, response.getStatus());
        
        verify(paymentRepository, times(1)).save(any(Payment.class));
        verify(kafkaProducerService, times(1)).publishPaymentCreatedEvent(any());
    }

    @Test
    void shouldGetPayment() {
        // Arrange
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .paymentReference("PAY-87654321")
                .customerId(102L)
                .merchantId(5002L)
                .amount(new BigDecimal("1500.00"))
                .currency("USD")
                .paymentMethod("UPI")
                .status(PaymentStatus.SUCCESS)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        // Act
        PaymentResponse response = paymentService.getPayment(paymentId);

        // Assert
        assertNotNull(response);
        assertEquals(paymentId, response.getPaymentId());
        assertEquals("PAY-87654321", response.getPaymentReference());
        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
    }

    @Test
    void shouldThrowWhenPaymentNotFound() {
        // Arrange
        UUID paymentId = UUID.randomUUID();
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(PaymentNotFoundException.class, () -> {
            paymentService.getPayment(paymentId);
        });
    }

    @Test
    void shouldProcessInitiatedPayment() {
        // Arrange
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.INITIATED)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(paymentProcessor.process(payment)).thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);

        // Act
        ProcessPaymentResponse response = paymentService.processPayment(paymentId);

        // Assert
        assertNotNull(response);
        assertEquals(paymentId, response.getPaymentId());
        assertEquals(PaymentStatus.SUCCESS, response.getStatus());
        assertEquals("Payment processed successfully", response.getMessage());

        verify(paymentProcessor, times(1)).process(payment);
        verify(paymentRepository, times(1)).save(payment);
    }

    @Test
    void shouldMovePaymentToFailed() {
        // Arrange
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.INITIATED)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(paymentProcessor.process(payment)).thenReturn(false);
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);

        // Act
        ProcessPaymentResponse response = paymentService.processPayment(paymentId);

        // Assert
        assertNotNull(response);
        assertEquals(paymentId, response.getPaymentId());
        assertEquals(PaymentStatus.FAILED, response.getStatus());
        assertEquals("Payment processing failed", response.getMessage());

        verify(paymentProcessor, times(1)).process(payment);
        verify(paymentRepository, times(1)).save(payment);
    }

    @Test
    void shouldNotProcessSuccessfulPayment() {
        // Arrange
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.SUCCESS)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        // Act & Assert
        assertThrows(InvalidPaymentStateException.class, () -> {
            paymentService.processPayment(paymentId);
        });

        verify(paymentProcessor, never()).process(any());
        verify(paymentRepository, never()).save(any());
    }
}
