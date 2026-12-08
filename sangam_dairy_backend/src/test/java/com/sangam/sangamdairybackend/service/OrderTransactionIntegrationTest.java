package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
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

class OrderTransactionIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRollbackOrderWhenOrderItemInsertFails() {

        String orderKey = "rollback-" + UUID.randomUUID();

        OrderCreateRequest request = new OrderCreateRequest();
        request.setCustomerName("Rollback Test");
        request.setPhone("9876543210");
        request.setAddress("Test Address");
        request.setOrderKey(orderKey);
        request.setTotalAmount(100.0);
        request.setPaymentMethod("UPI");
        request.setPaymentStatus("PENDING");

        OrderCreateRequest.OrderItemRequest item =
                new OrderCreateRequest.OrderItemRequest();

        item.setProductId(1L);
        item.setProductName("Rollback Test Product");
        item.setPrice(new BigDecimal("100000000.00"));
        item.setQuantity(1);

        request.setItems(List.of(item));

        assertThrows(
            RuntimeException.class,
            () -> orderService.createOrder(request)
        );

        Integer orderCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM orders WHERE order_key = ?",
            Integer.class,
            orderKey
        );

        assertEquals(0, orderCount,
            "Order should be rolled back when item insertion fails");
    }
}
