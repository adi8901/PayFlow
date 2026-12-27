package com.payflow.payment.service;

import com.payflow.payment.dto.PaymentAuditResponse;
import com.payflow.payment.entity.PaymentAuditLog;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.PaymentNotFoundException;
import com.payflow.payment.repository.PaymentAuditLogRepository;
import com.payflow.payment.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentAuditServiceTest {

    @Mock
    private PaymentAuditLogRepository auditLogRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private PaymentAuditService auditService;

    @Test
    void shouldPersistAuditLogEntry() {
        UUID paymentId = UUID.randomUUID();

        auditService.record(
                paymentId,
                "PAYMENT_CREATED",
                null,
                PaymentStatus.PROCESSING,
                "payment-service",
                "Created payment");

        ArgumentCaptor<PaymentAuditLog> captor = ArgumentCaptor.forClass(PaymentAuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        PaymentAuditLog saved = captor.getValue();
        assertEquals(paymentId, saved.getPaymentId());
        assertEquals("PAYMENT_CREATED", saved.getEventType());
        assertNull(saved.getPreviousStatus());
        assertEquals(PaymentStatus.PROCESSING, saved.getNewStatus());
        assertEquals("payment-service", saved.getActor());
    }

    @Test
    void shouldReturnAuditHistoryChronologically() {
        UUID paymentId = UUID.randomUUID();
        when(paymentRepository.existsById(paymentId)).thenReturn(true);
        when(auditLogRepository.findByPaymentIdOrderByCreatedAtAsc(paymentId))
                .thenReturn(List.of(
                        PaymentAuditLog.builder()
                                .id(UUID.randomUUID())
                                .paymentId(paymentId)
                                .eventType("PAYMENT_CREATED")
                                .newStatus(PaymentStatus.PROCESSING)
                                .actor("payment-service")
                                .createdAt(LocalDateTime.now().minusSeconds(10))
                                .build(),
                        PaymentAuditLog.builder()
                                .id(UUID.randomUUID())
                                .paymentId(paymentId)
                                .eventType("FRAUD_APPROVED")
                                .previousStatus(PaymentStatus.PROCESSING)
                                .newStatus(PaymentStatus.APPROVED)
                                .actor("fraud-service")
                                .createdAt(LocalDateTime.now())
                                .build()));

        List<PaymentAuditResponse> history = auditService.getAuditHistory(paymentId);

        assertEquals(2, history.size());
        assertEquals("PAYMENT_CREATED", history.get(0).getEventType());
        assertEquals("FRAUD_APPROVED", history.get(1).getEventType());
    }

    @Test
    void shouldThrowWhenFetchingAuditForUnknownPayment() {
        UUID paymentId = UUID.randomUUID();
        when(paymentRepository.existsById(paymentId)).thenReturn(false);

        assertThrows(PaymentNotFoundException.class, () -> auditService.getAuditHistory(paymentId));
    }
}
