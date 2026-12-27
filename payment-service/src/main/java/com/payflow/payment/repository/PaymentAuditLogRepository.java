package com.payflow.payment.repository;

import com.payflow.payment.entity.PaymentAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentAuditLogRepository extends JpaRepository<PaymentAuditLog, UUID> {
    List<PaymentAuditLog> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
}
