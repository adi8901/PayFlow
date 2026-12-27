package com.payflow.payment.service;

import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.entity.IdempotencyKey;
import com.payflow.payment.entity.IdempotencyStatus;
import com.payflow.payment.exception.IdempotencyConflictException;
import com.payflow.payment.repository.IdempotencyKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Slf4j
public class IdempotencyService {

    private static final int MAX_KEY_LENGTH = 255;

    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final PlatformTransactionManager transactionManager;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public IdempotentResult executeCreatePayment(
            String rawKey,
            CreatePaymentRequest request,
            Supplier<PaymentResponse> action) {

        String key = rawKey.trim();
        if (key.isEmpty()) {
            throw new IllegalArgumentException("Idempotency-Key header must not be blank");
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("Idempotency-Key header must not exceed " + MAX_KEY_LENGTH + " characters");
        }

        String requestHash = computeRequestHash(request);

        Optional<IdempotencyKey> existing = idempotencyKeyRepository.findById(key);
        if (existing.isPresent()) {
            return handleExisting(existing.get(), requestHash);
        }

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        try {
            return txTemplate.execute(status -> {
                IdempotencyKey record = IdempotencyKey.builder()
                        .idempotencyKey(key)
                        .requestHash(requestHash)
                        .status(IdempotencyStatus.IN_PROGRESS)
                        .build();

                // Flush immediately so PostgreSQL enforces the PRIMARY KEY before running the payment action.
                idempotencyKeyRepository.saveAndFlush(record);

                PaymentResponse response = action.get();

                record.setStatus(IdempotencyStatus.COMPLETED);
                record.setResponseStatus(HttpStatus.CREATED.value());
                record.setResponseBody(jsonMapper.writeValueAsString(response));
                record.setPaymentId(response.getPaymentId());
                idempotencyKeyRepository.saveAndFlush(record);

                return new IdempotentResult(response, HttpStatus.CREATED, false);
            });
        } catch (DataIntegrityViolationException ex) {
            log.warn("Concurrent duplicate request detected for Idempotency-Key: {}", key);
            IdempotencyKey winner = idempotencyKeyRepository.findById(key)
                    .orElseThrow(() -> new IdempotencyConflictException(
                            "IDEMPOTENCY_REQUEST_IN_PROGRESS",
                            "A duplicate request with this Idempotency-Key could not be resolved. Please retry."));
            return handleExisting(winner, requestHash);
        }
    }

    private IdempotentResult handleExisting(IdempotencyKey existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(
                    "IDEMPOTENCY_KEY_REUSE_CONFLICT",
                    "Idempotency-Key has already been used with a different request payload");
        }

        if (existing.getStatus() == IdempotencyStatus.IN_PROGRESS) {
            throw new IdempotencyConflictException(
                    "IDEMPOTENCY_REQUEST_IN_PROGRESS",
                    "A request with this Idempotency-Key is currently being processed");
        }

        PaymentResponse storedResponse = jsonMapper.readValue(existing.getResponseBody(), PaymentResponse.class);
        HttpStatus status = existing.getResponseStatus() != null
                ? HttpStatus.valueOf(existing.getResponseStatus())
                : HttpStatus.CREATED;

        log.info("Replaying stored response for Idempotency-Key: {} (paymentId: {})",
                existing.getIdempotencyKey(), existing.getPaymentId());
        return new IdempotentResult(storedResponse, status, true);
    }

    String computeRequestHash(CreatePaymentRequest request) {
        String amount = request.getAmount() != null
                ? request.getAmount().stripTrailingZeros().toPlainString()
                : "";
        String currency = request.getCurrency() != null ? request.getCurrency().toUpperCase() : "";
        String method = request.getPaymentMethod() != null ? request.getPaymentMethod().toUpperCase() : "";
        String canonical = request.getCustomerId() + "|" + request.getMerchantId() + "|"
                + amount + "|" + currency + "|" + method;

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public record IdempotentResult(PaymentResponse response, HttpStatus status, boolean replayed) {
    }
}
