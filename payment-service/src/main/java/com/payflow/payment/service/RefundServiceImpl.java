package com.payflow.payment.service;

import com.payflow.payment.dto.CreateRefundRequest;
import com.payflow.payment.dto.RefundResponse;
import com.payflow.payment.entity.Payment;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.entity.Refund;
import com.payflow.payment.entity.RefundStatus;
import com.payflow.payment.exception.ExcessRefundException;
import com.payflow.payment.exception.InvalidRefundException;
import com.payflow.payment.exception.PaymentNotFoundException;
import com.payflow.payment.repository.PaymentRepository;
import com.payflow.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundServiceImpl implements RefundService {

    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final RefundProcessor refundProcessor;
    private final PaymentAuditService paymentAuditService;

    @Override
    @Transactional
    public RefundResponse createRefund(UUID paymentId, CreateRefundRequest request) {
        log.info("Creating refund for payment: {}", paymentId);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found with id: " + paymentId));

        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            log.error("Cannot refund payment {} because it is in {} state", paymentId, payment.getStatus());
            throw new InvalidRefundException(
                    String.format("Payment cannot be refunded because it is in %s state. Only SUCCESS payments can be refunded.", payment.getStatus())
            );
        }

        List<Refund> existingRefunds = refundRepository.findByPaymentId(paymentId);
        
        BigDecimal totalRefunded = existingRefunds.stream()
                .filter(r -> r.getStatus() != RefundStatus.FAILED)
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalRefunded.add(request.getAmount()).compareTo(payment.getAmount()) > 0) {
            log.error("Refund amount {} exceeds remaining balance for payment {}", request.getAmount(), paymentId);
            throw new ExcessRefundException(
                    String.format("Cannot process refund of %s. Total refunded would exceed payment amount of %s. Remaining refundable balance is %s.",
                            request.getAmount(), payment.getAmount(), payment.getAmount().subtract(totalRefunded))
            );
        }

        String refundRef = "REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Refund refund = Refund.builder()
                .paymentId(paymentId)
                .refundReference(refundRef)
                .amount(request.getAmount())
                .reason(request.getReason())
                .status(RefundStatus.INITIATED)
                .build();

        refund = refundRepository.save(refund);

        boolean isSuccess = refundProcessor.process(refund);

        if (isSuccess) {
            refund.setStatus(RefundStatus.SUCCESS);
        } else {
            refund.setStatus(RefundStatus.FAILED);
        }

        refund = refundRepository.save(refund);

        paymentAuditService.record(
                paymentId,
                isSuccess ? "REFUND_SUCCEEDED" : "REFUND_FAILED",
                payment.getStatus(),
                payment.getStatus(),
                "payment-service",
                "Refund " + refund.getRefundReference() + " for amount " + refund.getAmount()
                        + " ended with status " + refund.getStatus());

        return mapToResponse(refund);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RefundResponse> getRefundsByPaymentId(UUID paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new PaymentNotFoundException("Payment not found with id: " + paymentId);
        }

        return refundRepository.findByPaymentId(paymentId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private RefundResponse mapToResponse(Refund refund) {
        return RefundResponse.builder()
                .id(refund.getId())
                .refundReference(refund.getRefundReference())
                .paymentId(refund.getPaymentId())
                .amount(refund.getAmount())
                .status(refund.getStatus())
                .reason(refund.getReason())
                .createdAt(refund.getCreatedAt())
                .build();
    }
}
