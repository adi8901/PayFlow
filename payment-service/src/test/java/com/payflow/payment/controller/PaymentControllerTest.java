package com.payflow.payment.controller;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentAuditResponse;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.GlobalExceptionHandler;
import com.payflow.payment.exception.IdempotencyConflictException;
import com.payflow.payment.exception.InvalidPaymentStateException;
import com.payflow.payment.exception.ProcessorUnavailableException;
import com.payflow.payment.service.IdempotencyService;
import com.payflow.payment.service.PaymentAuditService;
import com.payflow.payment.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class PaymentControllerTest {

    private MockMvc mockMvc;

    @Mock
    private PaymentService paymentService;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private PaymentAuditService paymentAuditService;

    @InjectMocks
    private PaymentController paymentController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(paymentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldCreatePayment() throws Exception {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .customerId(101L)
                .merchantId(5001L)
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .paymentMethod("CARD")
                .build();

        UUID paymentId = UUID.randomUUID();
        PaymentResponse response = PaymentResponse.builder()
                .paymentId(paymentId)
                .paymentReference("PAY-123")
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .status(PaymentStatus.INITIATED)
                .build();

        when(paymentService.createPayment(any(CreatePaymentRequest.class))).thenReturn(response);

        String requestJson = """
                {
                    "customerId": 101,
                    "merchantId": 5001,
                    "amount": 5000.00,
                    "currency": "INR",
                    "paymentMethod": "CARD"
                }
                """;

        mockMvc.perform(post("/api/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentId").value(paymentId.toString()))
                .andExpect(jsonPath("$.status").value("INITIATED"));
    }

    @Test
    void shouldProcessPayment() throws Exception {
        UUID paymentId = UUID.randomUUID();
        ProcessPaymentResponse response = ProcessPaymentResponse.builder()
                .paymentId(paymentId)
                .status(PaymentStatus.SUCCESS)
                .message("Payment processed successfully")
                .build();

        when(paymentService.processPayment(eq(paymentId))).thenReturn(response);

        mockMvc.perform(post("/api/v1/payments/{paymentId}/process", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(paymentId.toString()))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.message").value("Payment processed successfully"));
    }

    @Test
    void shouldReturnConflictOnInvalidState() throws Exception {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.processPayment(eq(paymentId)))
                .thenThrow(new InvalidPaymentStateException("Payment cannot be processed because it is in SUCCESS state"));

        mockMvc.perform(post("/api/v1/payments/{paymentId}/process", paymentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_PAYMENT_STATE"))
                .andExpect(jsonPath("$.message").value("Payment cannot be processed because it is in SUCCESS state"))
                .andExpect(jsonPath("$.path").value("/api/v1/payments/" + paymentId + "/process"));
    }

    @Test
    void shouldReplayPaymentResponseWhenIdempotencyKeyMatches() throws Exception {
        UUID paymentId = UUID.randomUUID();
        PaymentResponse replayedResponse = PaymentResponse.builder()
                .paymentId(paymentId)
                .paymentReference("PAY-IDEM-1")
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .status(PaymentStatus.PROCESSING)
                .build();

        when(idempotencyService.executeCreatePayment(eq("idem-123"), any(CreatePaymentRequest.class), any()))
                .thenReturn(new IdempotencyService.IdempotentResult(replayedResponse, HttpStatus.CREATED, true));

        String requestJson = """
                {
                    "customerId": 101,
                    "merchantId": 5001,
                    "amount": 5000.00,
                    "currency": "INR",
                    "paymentMethod": "CARD"
                }
                """;

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.paymentId").value(paymentId.toString()))
                .andExpect(jsonPath("$.paymentReference").value("PAY-IDEM-1"));
    }

    @Test
    void shouldReturnConflictWhenIdempotencyKeyReusedWithDifferentPayload() throws Exception {
        when(idempotencyService.executeCreatePayment(eq("idem-123"), any(CreatePaymentRequest.class), any()))
                .thenThrow(new IdempotencyConflictException(
                        "IDEMPOTENCY_KEY_REUSE_CONFLICT",
                        "Idempotency-Key has already been used with a different request payload"));

        String requestJson = """
                {
                    "customerId": 101,
                    "merchantId": 5001,
                    "amount": 9000.00,
                    "currency": "INR",
                    "paymentMethod": "CARD"
                }
                """;

        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "idem-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_REUSE_CONFLICT"));
    }

    @Test
    void shouldReturn503WhenPaymentGatewayCircuitIsOpen() throws Exception {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.processPayment(eq(paymentId)))
                .thenThrow(new ProcessorUnavailableException("Payment gateway is temporarily unavailable (circuit open)."));

        mockMvc.perform(post("/api/v1/payments/{paymentId}/process", paymentId))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.error").value("PAYMENT_GATEWAY_UNAVAILABLE"));
    }

    @Test
    void shouldReturn409OnOptimisticLockConflict() throws Exception {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.processPayment(eq(paymentId)))
                .thenThrow(new ObjectOptimisticLockingFailureException("Payment", paymentId));

        mockMvc.perform(post("/api/v1/payments/{paymentId}/process", paymentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void shouldReturnPaymentAuditHistory() throws Exception {
        UUID paymentId = UUID.randomUUID();
        PaymentAuditResponse entry = PaymentAuditResponse.builder()
                .id(UUID.randomUUID())
                .paymentId(paymentId)
                .eventType("PAYMENT_CREATED")
                .newStatus(PaymentStatus.PROCESSING)
                .actor("payment-service")
                .details("Created payment")
                .build();

        when(paymentAuditService.getAuditHistory(eq(paymentId))).thenReturn(List.of(entry));

        mockMvc.perform(get("/api/v1/payments/{paymentId}/audit", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventType").value("PAYMENT_CREATED"))
                .andExpect(jsonPath("$[0].newStatus").value("PROCESSING"))
                .andExpect(jsonPath("$[0].actor").value("payment-service"));
    }
}
