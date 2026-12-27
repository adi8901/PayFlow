package com.payflow.payment.service;

import com.payflow.payment.dto.CreateRefundRequest;
import com.payflow.payment.dto.RefundResponse;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.entity.Refund;
import com.payflow.payment.entity.RefundStatus;
import com.payflow.payment.exception.ExcessRefundException;
import com.payflow.payment.exception.InvalidRefundException;
import com.payflow.payment.repository.PaymentRepository;
import com.payflow.payment.repository.RefundRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class RefundServiceTest {

    @Mock
    private RefundRepository refundRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RefundProcessor refundProcessor;

    @Mock
    private PaymentAuditService paymentAuditService;

    @InjectMocks
    private RefundServiceImpl refundService;

    @Test
    void shouldCreatePartialRefund() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .amount(new BigDecimal("10000.00"))
                .status(PaymentStatus.SUCCESS)
                .build();

        CreateRefundRequest request = CreateRefundRequest.builder()
                .amount(new BigDecimal("3000.00"))
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(refundRepository.findByPaymentId(paymentId)).thenReturn(Collections.emptyList());
        when(refundRepository.save(any(Refund.class))).thenAnswer(i -> i.getArguments()[0]);
        when(refundProcessor.process(any(Refund.class))).thenReturn(true);

        RefundResponse response = refundService.createRefund(paymentId, request);

        assertEquals(new BigDecimal("3000.00"), response.getAmount());
        assertEquals(RefundStatus.SUCCESS, response.getStatus());
        verify(refundRepository, times(2)).save(any(Refund.class)); // save as initiated, then as success
    }

    @Test
    void shouldRejectInvalidStateTransition() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .amount(new BigDecimal("10000.00"))
                .status(PaymentStatus.INITIATED)
                .build();

        CreateRefundRequest request = CreateRefundRequest.builder()
                .amount(new BigDecimal("3000.00"))
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        assertThrows(InvalidRefundException.class, () -> refundService.createRefund(paymentId, request));
    }

    @Test
    void shouldRejectExcessRefund() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .amount(new BigDecimal("10000.00"))
                .status(PaymentStatus.SUCCESS)
                .build();

        Refund existingRefund = Refund.builder()
                .amount(new BigDecimal("8000.00"))
                .status(RefundStatus.SUCCESS)
                .build();

        CreateRefundRequest request = CreateRefundRequest.builder()
                .amount(new BigDecimal("3000.00"))
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(refundRepository.findByPaymentId(paymentId)).thenReturn(List.of(existingRefund));

        assertThrows(ExcessRefundException.class, () -> refundService.createRefund(paymentId, request));
    }
}
