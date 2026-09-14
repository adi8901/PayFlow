package com.payflow.payment.service;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;
import com.payflow.payment.entity.PaymentStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.UUID;

public interface PaymentService {
    PaymentResponse createPayment(CreatePaymentRequest request);
    PaymentResponse getPayment(UUID paymentId);
    ProcessPaymentResponse processPayment(UUID paymentId);
    Page<PaymentResponse> searchPayments(Long customerId, Long merchantId, PaymentStatus status, String currency, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable);
}
