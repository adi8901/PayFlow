package com.payflow.payment.service;

import com.payflow.payment.dto.CreateRefundRequest;
import com.payflow.payment.dto.RefundResponse;

import java.util.List;
import java.util.UUID;

public interface RefundService {
    RefundResponse createRefund(UUID paymentId, CreateRefundRequest request);
    List<RefundResponse> getRefundsByPaymentId(UUID paymentId);
}
