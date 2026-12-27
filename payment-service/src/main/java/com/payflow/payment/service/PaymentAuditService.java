package com.payflow.payment.service;

import com.payflow.payment.dto.PaymentAuditResponse;
import com.payflow.payment.entity.PaymentAuditLog;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.PaymentNotFoundException;
import com.payflow.payment.repository.PaymentAuditLogRepository;
import com.payflow.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentAuditService {

    private final PaymentAuditLogRepository auditLogRepository;
    private final PaymentRepository paymentRepository;

    @Transactional
    public void record(
            UUID paymentId,
            String eventType,
            PaymentStatus previousStatus,
            PaymentStatus newStatus,
            String actor,
            String details) {

        PaymentAuditLog entry = PaymentAuditLog.builder()
                .paymentId(paymentId)
                .eventType(eventType)
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .actor(actor)
                .details(details)
                .build();

        auditLogRepository.save(entry);
        log.debug("Audit logged for payment {}: {} ({} -> {}) by {}",
                paymentId, eventType, previousStatus, newStatus, actor);
    }

    @Transactional(readOnly = true)
    public List<PaymentAuditResponse> getAuditHistory(UUID paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new PaymentNotFoundException("Payment not found with id: " + paymentId);
        }

        return auditLogRepository.findByPaymentIdOrderByCreatedAtAsc(paymentId)
                .stream()
                .map(entry -> PaymentAuditResponse.builder()
                        .id(entry.getId())
                        .paymentId(entry.getPaymentId())
                        .eventType(entry.getEventType())
                        .previousStatus(entry.getPreviousStatus())
                        .newStatus(entry.getNewStatus())
                        .actor(entry.getActor())
                        .details(entry.getDetails())
                        .createdAt(entry.getCreatedAt())
                        .build())
                .toList();
    }
}
