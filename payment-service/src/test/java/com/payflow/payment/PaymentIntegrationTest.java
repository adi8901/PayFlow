package com.payflow.payment;

import com.payflow.payment.controller.PaymentController;
import com.payflow.payment.dto.CreatePaymentRequest;
import com.payflow.payment.dto.PaymentResponse;
import com.payflow.payment.dto.ProcessPaymentResponse;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Testcontainers
@Disabled("Requires a valid Docker environment to run Testcontainers")
public class PaymentIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.url", postgres::getJdbcUrl);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
    }

    @Autowired
    private PaymentController paymentController;

    @Test
    void shouldCreateAndProcessPayment() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .customerId(999L)
                .merchantId(888L)
                .amount(new BigDecimal("150.00"))
                .currency("USD")
                .paymentMethod("CARD")
                .build();

        // 1. Create Payment
        ResponseEntity<PaymentResponse> createResponse = paymentController.createPayment(request);
        assertEquals(HttpStatus.CREATED, createResponse.getStatusCode());
        assertNotNull(createResponse.getBody());
        assertEquals("INITIATED", createResponse.getBody().getStatus().name());

        UUID paymentId = createResponse.getBody().getPaymentId();

        // 2. Process Payment
        ResponseEntity<ProcessPaymentResponse> processResponse = paymentController.processPayment(paymentId);
        assertEquals(HttpStatus.OK, processResponse.getStatusCode());
        assertNotNull(processResponse.getBody());
        assertEquals("SUCCESS", processResponse.getBody().getStatus().name());

        // 3. Search Payments
        ResponseEntity<Page<PaymentResponse>> searchResponse = paymentController.searchPayments(
                999L, null, null, null, null, null, PageRequest.of(0, 10));
        assertEquals(HttpStatus.OK, searchResponse.getStatusCode());
        assertNotNull(searchResponse.getBody());
        assertTrue(searchResponse.getBody().getContent().stream()
                .anyMatch(p -> p.getPaymentId().equals(paymentId)));
    }
}
