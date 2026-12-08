package com.sangam.sangamdairybackend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_integration_test",
    "spring.datasource.username=postgres",
    "spring.datasource.password=${DB_TEST_PASSWORD}",
    "spring.flyway.enabled=false",
    "support.service-jwt.secret=U2FuZ2FtRGFpcnlJbnRlZ3JhdGlvblRlc3RTZWNyZXRLZXkzMkJ5dGVzISE=",
    "support.service-jwt.issuer=test-integration",
    "support.service-jwt.audience=test-integration-audience",
    "support.service-jwt.subject=test-integration-subject",
    "support.service-jwt.scope=test-integration-scope",
    "spring.jpa.hibernate.ddl-auto=validate"
})
@Transactional
class PaymentControllerIntegrationTest {

    @Autowired
    private PaymentController paymentController;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String createTestOrder() {
        String orderKey = "payment-test-" + UUID.randomUUID();

        jdbcTemplate.update(
            """
            INSERT INTO orders
            (customer_name, order_date, order_key,
             payment_method, status, total_amount)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            "Payment Integration Test",
            Timestamp.valueOf(LocalDateTime.now()),
            orderKey,
            "UPI",
            "PLACED",
            500.0
        );

        return orderKey;
    }

    private PaymentController.PaymentRequest validRequest(
            String orderKey, String paymentReference) {

        PaymentController.PaymentRequest request =
            new PaymentController.PaymentRequest();

        request.setOrderKey(orderKey);
        request.setPaymentReference(paymentReference);
        request.setAmount(new BigDecimal("500.00"));
        request.setPaymentMethod("UPI");

        return request;
    }

    @Test
    void shouldPersistPaymentForExistingPostgresOrder() {

        String orderKey = createTestOrder();
        String reference = "PAY-" + UUID.randomUUID();

        PaymentController.PaymentRequest request =
            validRequest(orderKey, reference);

        paymentController.createPayment(request);

        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM payments WHERE payment_reference = ?",
            Integer.class,
            reference
        );

        assertEquals(1, count);

        String savedOrderKey = jdbcTemplate.queryForObject(
            "SELECT order_key FROM payments WHERE payment_reference = ?",
            String.class,
            reference
        );

        assertEquals(orderKey, savedOrderKey);
    }

    @Test
    void shouldRejectPaymentForUnknownOrder() {

        String unknownOrder = "UNKNOWN-" + UUID.randomUUID();

        PaymentController.PaymentRequest request =
            validRequest(
                unknownOrder,
                "PAY-" + UUID.randomUUID()
            );

        assertThrows(
            IllegalArgumentException.class,
            () -> paymentController.createPayment(request)
        );
    }

    @Test
    void shouldRejectDuplicatePaymentReferenceInPostgres() {

        String orderKey = createTestOrder();
        String reference = "PAY-" + UUID.randomUUID();

        PaymentController.PaymentRequest request =
            validRequest(orderKey, reference);

        paymentController.createPayment(request);

        assertThrows(
            IllegalArgumentException.class,
            () -> paymentController.createPayment(request)
        );

        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM payments WHERE payment_reference = ?",
            Integer.class,
            reference
        );

        assertEquals(1, count);
    }
}
