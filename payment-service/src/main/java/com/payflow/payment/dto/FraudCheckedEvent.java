package com.payflow.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FraudCheckedEvent {
    private String eventId;
    private String paymentId;
    private String decision; // APPROVED or REJECTED
    private String reason;
}
