package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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

        Map<String, Object> product = jdbcTemplate.queryForMap(
            "SELECT id, name, price, pack_size FROM products " +
            "WHERE active = true AND price > 0 " +
            "AND pack_size IS NOT NULL " +
            "AND (variants IS NULL OR variants = '') " +
            "ORDER BY id LIMIT 1"
        );

        Long productId = ((Number) product.get("id")).longValue();
        String productName = (String) product.get("name");
        String packSize = (String) product.get("pack_size");
        BigDecimal price = new BigDecimal(product.get("price").toString());

        BigDecimal total = price.compareTo(new BigDecimal("500.00")) >= 0
                ? price : price.add(new BigDecimal("40.00"));

        jdbcTemplate.execute(
            "CREATE OR REPLACE FUNCTION test_fail_order_item_insert() " +
            "RETURNS trigger LANGUAGE plpgsql AS $$ " +
            "BEGIN RAISE EXCEPTION 'Intentional integration test failure'; " +
            "END; $$"
        );

        jdbcTemplate.execute(
            "DROP TRIGGER IF EXISTS test_order_item_failure ON order_items"
        );

        jdbcTemplate.execute(
            "CREATE TRIGGER test_order_item_failure " +
            "BEFORE INSERT ON order_items " +
            "FOR EACH ROW EXECUTE FUNCTION test_fail_order_item_insert()"
        );

        try {
            OrderCreateRequest request = new OrderCreateRequest();
            request.setCustomerName("Rollback Test");
            request.setPhone("9876543210");
            request.setAddress("Test Address");
            request.setOrderKey(orderKey);
            request.setTotalAmount(total.doubleValue());
            request.setPaymentMethod("UPI");
            request.setPaymentStatus("PENDING");

            OrderCreateRequest.OrderItemRequest item =
                    new OrderCreateRequest.OrderItemRequest();

            item.setProductId(productId);
            item.setProductName(productName);
            item.setPackSize(packSize);
            item.setPrice(price);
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
                "Order should roll back when order item insertion fails");

        } finally {
            jdbcTemplate.execute(
                "DROP TRIGGER IF EXISTS test_order_item_failure ON order_items"
            );
            jdbcTemplate.execute(
                "DROP FUNCTION IF EXISTS test_fail_order_item_insert()"
            );
        }
    }

    @Test
    void shouldCreateOrderUsingActualDatabaseVariantPrice() throws Exception {
        Map<String, Object> product = jdbcTemplate.queryForMap(
            "SELECT id, name, variants FROM products WHERE name = ? AND active = true",
            "Double Toned Milk"
        );

        JsonNode variants = new ObjectMapper().readTree((String) product.get("variants"));
        JsonNode selected = null;

        for (JsonNode variant : variants) {
            if ("180 ML".equalsIgnoreCase(variant.get("packSize").asText())) {
                selected = variant;
                break;
            }
        }

        assertNotNull(selected, "180 ML variant must exist in database");

        Long productId = ((Number) product.get("id")).longValue();
        BigDecimal price = selected.get("price").decimalValue();
        String orderKey = "variant-test-" + UUID.randomUUID();

        OrderCreateRequest request = new OrderCreateRequest();
        request.setCustomerName("Variant Integration Test");
        request.setPhone("9876543210");
        request.setAddress("Integration Test Address");
        request.setOrderKey(orderKey);
        request.setTotalAmount(price.add(new BigDecimal("40.00")).doubleValue());
        request.setPaymentMethod("UPI");
        request.setPaymentStatus("PENDING");

        OrderCreateRequest.OrderItemRequest item =
                new OrderCreateRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setProductName((String) product.get("name"));
        item.setPackSize("180 ML");
        item.setPrice(price);
        item.setQuantity(1);
        request.setItems(List.of(item));

        try {
            var savedOrder = orderService.createOrder(request);

            assertEquals(55.0, savedOrder.getTotalAmount(), 0.01);

            Map<String, Object> savedItem = jdbcTemplate.queryForMap(
                "SELECT price, pack_size FROM order_items WHERE order_id = ?",
                savedOrder.getId()
            );

            assertEquals(0, new BigDecimal(savedItem.get("price").toString())
                    .compareTo(new BigDecimal("15.00")));
            assertEquals("180 ML", savedItem.get("pack_size"));

        } finally {
            jdbcTemplate.update(
                "DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE order_key = ?)",
                orderKey
            );
            jdbcTemplate.update("DELETE FROM orders WHERE order_key = ?", orderKey);
        }
    }

    @Test
    void shouldApplyFreeDeliveryWhenSubtotalIsAtLeast500() throws Exception {
        Map<String, Object> product = jdbcTemplate.queryForMap(
            "SELECT id, name, variants FROM products WHERE name = ? AND active = true",
            "Double Toned Milk"
        );

        JsonNode variants = new ObjectMapper().readTree((String) product.get("variants"));
        JsonNode selected = null;

        for (JsonNode variant : variants) {
            if ("500 ML".equalsIgnoreCase(variant.get("packSize").asText())) {
                selected = variant;
                break;
            }
        }

        assertNotNull(selected);

        Long productId = ((Number) product.get("id")).longValue();
        BigDecimal price = selected.get("price").decimalValue();
        assertEquals(0, price.compareTo(new BigDecimal("30.00")));

        String orderKey = "free-delivery-" + UUID.randomUUID();

        OrderCreateRequest request = new OrderCreateRequest();
        request.setCustomerName("Free Delivery Test");
        request.setPhone("9876543210");
        request.setAddress("Integration Test Address");
        request.setOrderKey(orderKey);
        request.setTotalAmount(510.00);
        request.setPaymentMethod("UPI");
        request.setPaymentStatus("PENDING");

        OrderCreateRequest.OrderItemRequest item =
                new OrderCreateRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setProductName((String) product.get("name"));
        item.setPackSize("500 ML");
        item.setPrice(price);
        item.setQuantity(17);
        request.setItems(List.of(item));

        try {
            var savedOrder = orderService.createOrder(request);

            assertEquals(510.00, savedOrder.getTotalAmount(), 0.01);

        } finally {
            jdbcTemplate.update(
                "DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE order_key = ?)",
                orderKey
            );
            jdbcTemplate.update("DELETE FROM orders WHERE order_key = ?", orderKey);
        }
    }

    @Test
    void shouldRejectTamperedProductPrice() throws Exception {
        Map<String, Object> product = jdbcTemplate.queryForMap(
            "SELECT id, name FROM products WHERE name = ? AND active = true",
            "Double Toned Milk"
        );

        Long productId = ((Number) product.get("id")).longValue();
        String orderKey = "tampered-price-" + UUID.randomUUID();

        OrderCreateRequest request = new OrderCreateRequest();
        request.setCustomerName("Tampered Price Test");
        request.setPhone("9876543210");
        request.setAddress("Integration Test Address");
        request.setOrderKey(orderKey);
        request.setTotalAmount(60.00);
        request.setPaymentMethod("UPI");
        request.setPaymentStatus("PENDING");

        OrderCreateRequest.OrderItemRequest item =
                new OrderCreateRequest.OrderItemRequest();
        item.setProductId(productId);
        item.setProductName((String) product.get("name"));
        item.setPackSize("180 ML");
        item.setPrice(new BigDecimal("20.00"));
        item.setQuantity(1);
        request.setItems(List.of(item));

        assertThrows(
            IllegalArgumentException.class,
            () -> orderService.createOrder(request)
        );

        Integer orderCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM orders WHERE order_key = ?",
            Integer.class,
            orderKey
        );

        assertEquals(0, orderCount,
            "Tampered product price must not create an order");
    }

    @Test
    void shouldRejectIncorrectOrderTotal() throws Exception {
        Map<String, Object> product = jdbcTemplate.queryForMap(
            "SELECT id, name FROM products WHERE name = ? AND active = true",
            "Double Toned Milk"
        );

        String orderKey = "wrong-total-" + UUID.randomUUID();

        OrderCreateRequest request = new OrderCreateRequest();
        request.setCustomerName("Wrong Total Test");
        request.setPhone("9876543210");
        request.setAddress("Integration Test Address");
        request.setOrderKey(orderKey);
        request.setTotalAmount(100.00);
        request.setPaymentMethod("UPI");
        request.setPaymentStatus("PENDING");

        OrderCreateRequest.OrderItemRequest item =
                new OrderCreateRequest.OrderItemRequest();
        item.setProductId(((Number) product.get("id")).longValue());
        item.setProductName((String) product.get("name"));
        item.setPackSize("180 ML");
        item.setPrice(new BigDecimal("15.00"));
        item.setQuantity(1);
        request.setItems(List.of(item));

        assertThrows(
            IllegalArgumentException.class,
            () -> orderService.createOrder(request)
        );

        Integer orderCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM orders WHERE order_key = ?",
            Integer.class,
            orderKey
        );

        assertEquals(0, orderCount,
            "Incorrect order total must not create an order");
    }
}
