package com.payflow.payment.service;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;

import java.util.UUID;

public interface PaymentService {
    PaymentResponse createPayment(CreatePaymentRequest request);
    PaymentResponse getPayment(UUID paymentId);
    ProcessPaymentResponse processPayment(UUID paymentId);
}
