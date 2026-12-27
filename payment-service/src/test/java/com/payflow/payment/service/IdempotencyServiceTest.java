package com.payflow.payment.service;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.entity.IdempotencyKey;
import com.payflow.payment.entity.IdempotencyStatus;
import com.payflow.payment.entity.PaymentStatus;
import com.payflow.payment.exception.IdempotencyConflictException;
import com.payflow.payment.repository.IdempotencyKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private IdempotencyKeyRepository idempotencyKeyRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    private IdempotencyService idempotencyService;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        idempotencyService = new IdempotencyService(idempotencyKeyRepository, transactionManager);
    }

    private CreatePaymentRequest sampleRequest(String amount) {
        return CreatePaymentRequest.builder()
                .customerId(101L)
                .merchantId(5001L)
                .amount(new BigDecimal(amount))
                .currency("INR")
                .paymentMethod("CARD")
                .build();
    }

    private PaymentResponse sampleResponse(UUID paymentId) {
        return PaymentResponse.builder()
                .paymentId(paymentId)
                .paymentReference("PAY-IDEM001")
                .amount(new BigDecimal("5000.00"))
                .currency("INR")
                .status(PaymentStatus.PROCESSING)
                .build();
    }

    @Test
    void shouldCreatePaymentAndStoreCompletedIdempotencyRecord() {
        String key = "idem-key-1";
        CreatePaymentRequest request = sampleRequest("5000.00");
        UUID paymentId = UUID.randomUUID();
        PaymentResponse expected = sampleResponse(paymentId);

        when(idempotencyKeyRepository.findById(key)).thenReturn(Optional.empty());
        when(idempotencyKeyRepository.saveAndFlush(any(IdempotencyKey.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        IdempotencyService.IdempotentResult result = idempotencyService.executeCreatePayment(
                key, request, () -> expected);

        assertFalse(result.replayed());
        assertEquals(HttpStatus.CREATED, result.status());
        assertEquals(expected, result.response());

        ArgumentCaptor<IdempotencyKey> captor = ArgumentCaptor.forClass(IdempotencyKey.class);
        verify(idempotencyKeyRepository, times(2)).saveAndFlush(captor.capture());
        List<IdempotencyKey> saved = captor.getAllValues();
        IdempotencyKey finalState = saved.get(1);
        assertEquals(IdempotencyStatus.COMPLETED, finalState.getStatus());
        assertEquals(paymentId, finalState.getPaymentId());
        assertEquals(201, finalState.getResponseStatus());
        assertNotNull(finalState.getResponseBody());
    }

    @Test
    void shouldReplayOriginalResponseForDuplicateRequestWithoutCallingAction() {
        String key = "idem-key-replay";
        CreatePaymentRequest originalRequest = sampleRequest("5000.00");
        CreatePaymentRequest duplicateRequest = sampleRequest("5000");
        UUID paymentId = UUID.randomUUID();
        PaymentResponse stored = sampleResponse(paymentId);

        IdempotencyKey existing = IdempotencyKey.builder()
                .idempotencyKey(key)
                .requestHash(idempotencyService.computeRequestHash(originalRequest))
                .status(IdempotencyStatus.COMPLETED)
                .responseStatus(201)
                .responseBody(jsonMapper.writeValueAsString(stored))
                .paymentId(paymentId)
                .build();

        when(idempotencyKeyRepository.findById(key)).thenReturn(Optional.of(existing));

        AtomicInteger calls = new AtomicInteger();
        IdempotencyService.IdempotentResult result = idempotencyService.executeCreatePayment(
                key, duplicateRequest, () -> {
                    calls.incrementAndGet();
                    return sampleResponse(UUID.randomUUID());
                });

        assertTrue(result.replayed());
        assertEquals(HttpStatus.CREATED, result.status());
        assertEquals(stored, result.response());
        assertEquals(0, calls.get());
        verify(idempotencyKeyRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectReusedKeyWithDifferentPayload() {
        String key = "idem-key-mismatch";
        CreatePaymentRequest originalRequest = sampleRequest("5000.00");
        CreatePaymentRequest alteredRequest = sampleRequest("9999.00");

        IdempotencyKey existing = IdempotencyKey.builder()
                .idempotencyKey(key)
                .requestHash(idempotencyService.computeRequestHash(originalRequest))
                .status(IdempotencyStatus.COMPLETED)
                .responseStatus(201)
                .responseBody(jsonMapper.writeValueAsString(sampleResponse(UUID.randomUUID())))
                .build();

        when(idempotencyKeyRepository.findById(key)).thenReturn(Optional.of(existing));

        IdempotencyConflictException ex = assertThrows(
                IdempotencyConflictException.class,
                () -> idempotencyService.executeCreatePayment(key, alteredRequest, () -> sampleResponse(UUID.randomUUID())));

        assertEquals("IDEMPOTENCY_KEY_REUSE_CONFLICT", ex.getErrorCode());
    }

    @Test
    void shouldRejectDuplicateWhileOriginalRequestIsInProgress() {
        String key = "idem-key-in-progress";
        CreatePaymentRequest request = sampleRequest("5000.00");

        IdempotencyKey existing = IdempotencyKey.builder()
                .idempotencyKey(key)
                .requestHash(idempotencyService.computeRequestHash(request))
                .status(IdempotencyStatus.IN_PROGRESS)
                .build();

        when(idempotencyKeyRepository.findById(key)).thenReturn(Optional.of(existing));

        IdempotencyConflictException ex = assertThrows(
                IdempotencyConflictException.class,
                () -> idempotencyService.executeCreatePayment(key, request, () -> sampleResponse(UUID.randomUUID())));

        assertEquals("IDEMPOTENCY_REQUEST_IN_PROGRESS", ex.getErrorCode());
    }

    @Test
    void shouldHandleConcurrentDuplicateInsertRaceAndReplayWinnerResponse() {
        String key = "idem-key-race";
        CreatePaymentRequest request = sampleRequest("5000.00");
        UUID winnerPaymentId = UUID.randomUUID();
        PaymentResponse winnerResponse = sampleResponse(winnerPaymentId);

        IdempotencyKey winnerRecord = IdempotencyKey.builder()
                .idempotencyKey(key)
                .requestHash(idempotencyService.computeRequestHash(request))
                .status(IdempotencyStatus.COMPLETED)
                .responseStatus(201)
                .responseBody(jsonMapper.writeValueAsString(winnerResponse))
                .paymentId(winnerPaymentId)
                .build();

        // First lookup sees nothing; insert hits UNIQUE constraint; fallback lookup sees winner's committed record.
        when(idempotencyKeyRepository.findById(key))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winnerRecord));
        when(idempotencyKeyRepository.saveAndFlush(any(IdempotencyKey.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        AtomicInteger calls = new AtomicInteger();
        IdempotencyService.IdempotentResult result = idempotencyService.executeCreatePayment(
                key, request, () -> {
                    calls.incrementAndGet();
                    return sampleResponse(UUID.randomUUID());
                });

        assertTrue(result.replayed());
        assertEquals(HttpStatus.CREATED, result.status());
        assertEquals(winnerResponse, result.response());
        assertEquals(0, calls.get());
    }

    @Test
    void shouldReturnConflictWhenConcurrentRaceWinnerIsStillInProgress() {
        String key = "idem-key-race-pending";
        CreatePaymentRequest request = sampleRequest("5000.00");

        IdempotencyKey winnerInProgress = IdempotencyKey.builder()
                .idempotencyKey(key)
                .requestHash(idempotencyService.computeRequestHash(request))
                .status(IdempotencyStatus.IN_PROGRESS)
                .build();

        when(idempotencyKeyRepository.findById(key))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winnerInProgress));
        when(idempotencyKeyRepository.saveAndFlush(any(IdempotencyKey.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        IdempotencyConflictException ex = assertThrows(
                IdempotencyConflictException.class,
                () -> idempotencyService.executeCreatePayment(key, request, () -> sampleResponse(UUID.randomUUID())));

        assertEquals("IDEMPOTENCY_REQUEST_IN_PROGRESS", ex.getErrorCode());
    }

    @Test
    void shouldRejectBlankOrOversizedIdempotencyKey() {
        CreatePaymentRequest request = sampleRequest("5000.00");

        assertThrows(IllegalArgumentException.class,
                () -> idempotencyService.executeCreatePayment("   ", request, () -> sampleResponse(UUID.randomUUID())));

        assertThrows(IllegalArgumentException.class,
                () -> idempotencyService.executeCreatePayment("k".repeat(256), request, () -> sampleResponse(UUID.randomUUID())));
    }
}
