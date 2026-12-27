package com.payflow.payment.controller;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.CreateRefundRequest;
import com.payflow.payment.dto.PaymentAuditResponse;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;
import com.payflow.payment.dto.RefundResponse;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.service.IdempotencyService;
import com.payflow.payment.service.PaymentAuditService;
import com.payflow.payment.service.PaymentService;
import com.payflow.payment.service.RefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(name = "Payment Core", description = "Endpoints for managing payment lifecycle and refunds")
public class PaymentController {

    private final PaymentService paymentService;
    private final RefundService refundService;
    private final IdempotencyService idempotencyService;
    private final PaymentAuditService paymentAuditService;

    @GetMapping
    @Operation(summary = "Search payments", description = "Get paginated payment history with optional filters")
    public ResponseEntity<Page<PaymentResponse>> searchPayments(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long merchantId,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            Pageable pageable) {
        
        return ResponseEntity.ok(paymentService.searchPayments(customerId, merchantId, status, currency, startDate, endDate, pageable));
    }

    @PostMapping
    @Operation(summary = "Create a payment", description = "Initialize a new payment. Supply Idempotency-Key header to prevent duplicate payments.")
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        if (idempotencyKey == null) {
            return new ResponseEntity<>(paymentService.createPayment(request), HttpStatus.CREATED);
        }

        IdempotencyService.IdempotentResult result = idempotencyService.executeCreatePayment(
                idempotencyKey,
                request,
                () -> paymentService.createPayment(request));

        ResponseEntity.BodyBuilder responseBuilder = ResponseEntity.status(result.status());
        if (result.replayed()) {
            responseBuilder.header("X-Idempotency-Replayed", "true");
        }
        return responseBuilder.body(result.response());
    }

    public ResponseEntity<PaymentResponse> createPayment(CreatePaymentRequest request) {
        return createPayment(null, request);
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get payment details", description = "Fetch payment by its unique ID")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.getPayment(paymentId));
    }

    @PostMapping("/{paymentId}/process")
    @Operation(summary = "Process payment", description = "Transition a payment from INITIATED to SUCCESS/FAILED")
    public ResponseEntity<ProcessPaymentResponse> processPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.processPayment(paymentId));
    }

    @PostMapping("/{paymentId}/refunds")
    @Operation(summary = "Refund a payment", description = "Issue a full or partial refund for a successful payment")
    public ResponseEntity<RefundResponse> createRefund(@PathVariable UUID paymentId, @Valid @RequestBody CreateRefundRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(refundService.createRefund(paymentId, request));
    }

    @GetMapping("/{paymentId}/refunds")
    @Operation(summary = "Get refunds for a payment", description = "Fetch all refunds associated with a payment")
    public ResponseEntity<List<RefundResponse>> getRefunds(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(refundService.getRefundsByPaymentId(paymentId));
    }

    @GetMapping("/{paymentId}/audit")
    @Operation(summary = "Get payment audit history", description = "Fetch chronological audit logs for a payment")
    public ResponseEntity<List<PaymentAuditResponse>> getAuditHistory(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentAuditService.getAuditHistory(paymentId));
    }
}
