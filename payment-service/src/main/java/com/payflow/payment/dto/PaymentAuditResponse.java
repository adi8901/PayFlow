package com.payflow.payment.dto;

import com.payflow.payment.entity.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentAuditResponse {
    private UUID id;
    private UUID paymentId;
    private String eventType;
    private PaymentStatus previousStatus;
    private PaymentStatus newStatus;
    private String actor;
    private String details;
    private LocalDateTime createdAt;
}
