package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CartItemRepository;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.PaymentRepository;
import com.sangam.sangamdairybackend.service.CustomerJwtService;
import com.sangam.sangamdairybackend.service.CustomerPasswordSecurityService;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CartOrderSecurityIntegrationTest {

    private static final String PHONE_A = "9000000106";
    private static final String PHONE_B = "9000000107";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private CustomerJwtService jwtService;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Customer customerA;
    private Customer customerB;

    private String tokenA;
    private String tokenB;

    private Long productId;
    private Long inactiveProductId;

    private String productName;

    @BeforeEach
    void setUp() {

        customerA = null;
        customerB = null;
        productId = null;
        inactiveProductId = null;

        assertTrue(
                customerRepository.findByPhone(PHONE_A).isEmpty()
        );

        assertTrue(
                customerRepository.findByPhone(PHONE_B).isEmpty()
        );

        customerA = createCustomer(
                "Cart Order Test Customer A",
                PHONE_A
        );

        customerB = createCustomer(
                "Cart Order Test Customer B",
                PHONE_B
        );

        tokenA = jwtService.generateToken(customerA);
        tokenB = jwtService.generateToken(customerB);

        productName =
                "Cart Order Test Product " + UUID.randomUUID();

        productId = createProduct(productName, true);

        inactiveProductId = createProduct(
                "Inactive Test Product " + UUID.randomUUID(),
                false
        );
    }

    private Customer createCustomer(
            String name,
            String phone) {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer customer = new Customer();

        customer.setName(name);
        customer.setPhone(phone);

        customer.setEmail(
                "cart-order-test-" + UUID.randomUUID()
                        + "@example.test"
        );

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "CartOrderTestPassword@2026"
                )
        );

        customer.setActive(true);
        customer.setTotalOrders(0);
        customer.setTotalSpent(0.0);

        customer.setMobileVerified(true);
        customer.setMobileVerifiedAt(now);

        customer.setEmailVerified(true);
        customer.setEmailVerifiedAt(now);

        customer.setTokenVersion(0L);
        customer.setPasswordChangedAt(now);

        return customerRepository.saveAndFlush(customer);
    }

    private Long createProduct(
            String name,
            boolean active) {

        return jdbcTemplate.queryForObject(
                """
                INSERT INTO public.products
                (name, category, pack_size, price,
                 stock_quantity, active)
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                name,
                "INTEGRATION_TEST",
                "1 L",
                60.00,
                100,
                active
        );
    }

    @AfterEach
    void cleanUp() {

        deleteCustomerFixture(customerA);
        deleteCustomerFixture(customerB);

        if (productId != null) {

            jdbcTemplate.update(
                    "DELETE FROM public.products WHERE id = ?",
                    productId
            );
        }

        if (inactiveProductId != null) {

            jdbcTemplate.update(
                    "DELETE FROM public.products WHERE id = ?",
                    inactiveProductId
            );
        }
    }

    private void deleteCustomerFixture(Customer customer) {

        if (customer == null || customer.getId() == null) {
            return;
        }

        String customerId = customer.getId();

        jdbcTemplate.update(
                """
                DELETE FROM public.payments
                WHERE order_key IN (
                    SELECT order_key
                    FROM public.orders
                    WHERE customer_id = ?
                )
                """,
                customerId
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.order_items
                WHERE order_id IN (
                    SELECT id
                    FROM public.orders
                    WHERE customer_id = ?
                )
                """,
                customerId
        );

        jdbcTemplate.update(
                "DELETE FROM public.orders WHERE customer_id = ?",
                customerId
        );

        jdbcTemplate.update(
                "DELETE FROM public.cart_items WHERE customer_id = ?",
                customerId
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.customers
                WHERE id = ?
                  AND phone = ?
                  AND email = ?
                """,
                customerId,
                customer.getPhone(),
                customer.getEmail()
        );
    }

    private String bearer(String token) {

        return "Bearer " + token;
    }

    private ObjectNode cartRequest() {

        ObjectNode request =
                objectMapper.createObjectNode();

        request.put("productId", productId);
        request.put("packSize", "1 L");
        request.put("quantity", 2);

        return request;
    }

    private ObjectNode orderRequest() {

        ObjectNode request =
                objectMapper.createObjectNode();

        request.put("customerName", customerA.getName());
        request.put("phone", customerA.getPhone());
        request.put("address", "Integration Test Address");
        request.put("paymentMethod", "Cash on Delivery");
        request.put("paymentStatus", "PENDING");
        request.put("totalAmount", 160.00);

        ObjectNode item =
                request.putArray("items").addObject();

        item.put("productId", productId);
        item.put("productName", productName);
        item.put("packSize", "1 L");
        item.put("price", 60.00);
        item.put("quantity", 2);

        return request;
    }

    private Long createCartItem(String token)
            throws Exception {

        String response = mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cartRequest().toString())
        )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response)
                .get("id").asLong();
    }

    private Long createOrder(String token)
            throws Exception {

        String response = mockMvc.perform(
                post("/api/orders")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest().toString())
        )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response)
                .get("id").asLong();
    }

    @Test
    void unauthenticatedCartAccessIsRejected()
            throws Exception {

        mockMvc.perform(
                get("/api/cart/{key}", customerA.getId())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedCartCreationIsRejected()
            throws Exception {

        mockMvc.perform(
                post("/api/cart")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cartRequest().toString())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtCannotAccessCart()
            throws Exception {

        mockMvc.perform(
                get("/api/cart/{key}", customerA.getId())
                        .header(
                                "Authorization",
                                "Bearer invalid-token"
                        )
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void revokedJwtCannotAccessCart()
            throws Exception {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET token_version = token_version + 1
                WHERE id = ?
                """,
                customerA.getId()
        );

        mockMvc.perform(
                get("/api/cart/{key}", customerA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCanListOwnCart()
            throws Exception {

        Long itemId = createCartItem(tokenA);

        mockMvc.perform(
                get("/api/cart/{key}", customerA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(itemId))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCannotReadAnotherCustomersCart()
            throws Exception {

        createCartItem(tokenB);

        mockMvc.perform(
                get("/api/cart/{key}", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("Access denied."));
    }

    @Test
    void customerCartsRemainIndependent()
            throws Exception {

        Long itemA = createCartItem(tokenA);
        Long itemB = createCartItem(tokenB);

        assertNotEquals(itemA, itemB);

        mockMvc.perform(
                get("/api/cart/{key}", customerA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(itemA));

        mockMvc.perform(
                get("/api/cart/{key}", customerB.getId())
                        .header("Authorization", bearer(tokenB))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(itemB));
    }

    @Test
    void sharedGuestCartIsRejected()
            throws Exception {

        mockMvc.perform(
                get("/api/cart/guest_cart")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotCreateCartForAnotherCustomer()
            throws Exception {

        ObjectNode request = cartRequest();

        request.put("cartKey", customerB.getId());

        mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isForbidden());

        assertEquals(
                0L,
                cartItemRepository.countByCustomerId(
                        customerB.getId()
                )
        );
    }

    @Test
    void cartUsesAuthoritativeProductDetails()
            throws Exception {

        ObjectNode request = cartRequest();

        request.put("price", 0.01);
        request.put("productName", "Forged Product");
        request.put("customerId", customerB.getId());

        mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(60.00))
                .andExpect(jsonPath("$.productName")
                        .value(productName));

        assertEquals(
                1L,
                cartItemRepository.countByCustomerId(
                        customerA.getId()
                )
        );

        assertEquals(
                0L,
                cartItemRepository.countByCustomerId(
                        customerB.getId()
                )
        );
    }

    @Test
    void customerCanUpdateOwnCartItem()
            throws Exception {

        Long itemId = createCartItem(tokenA);

        mockMvc.perform(
                put("/api/cart/{id}", itemId)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity":3}
                                """)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(3));
    }

    @Test
    void customerCannotUpdateAnotherCustomersCartItem()
            throws Exception {

        Long itemId = createCartItem(tokenB);

        mockMvc.perform(
                put("/api/cart/{id}", itemId)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity":5}
                                """)
        )
                .andExpect(status().isNotFound());

        assertEquals(
                2,
                cartItemRepository.findById(itemId)
                        .orElseThrow()
                        .getQuantity()
        );
    }

    @Test
    void customerCannotDeleteAnotherCustomersCartItem()
            throws Exception {

        Long itemId = createCartItem(tokenB);

        mockMvc.perform(
                delete("/api/cart/{id}", itemId)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());

        assertTrue(cartItemRepository.existsById(itemId));
    }

    @Test
    void customerCanDeleteOwnCartItem()
            throws Exception {

        Long itemId = createCartItem(tokenA);

        mockMvc.perform(
                delete("/api/cart/{id}", itemId)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk());

        assertFalse(cartItemRepository.existsById(itemId));
    }

    @Test
    void customerCannotClearAnotherCustomersCart()
            throws Exception {

        Long itemId = createCartItem(tokenB);

        mockMvc.perform(
                delete(
                        "/api/cart/clear/{key}",
                        customerB.getId()
                )
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden());

        assertTrue(cartItemRepository.existsById(itemId));
    }

    @Test
    void clearingOwnCartPreservesOtherCustomersCart()
            throws Exception {

        Long itemA = createCartItem(tokenA);
        Long itemB = createCartItem(tokenB);

        mockMvc.perform(
                delete(
                        "/api/cart/clear/{key}",
                        customerA.getId()
                )
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk());

        assertFalse(cartItemRepository.existsById(itemA));
        assertTrue(cartItemRepository.existsById(itemB));
    }

    @Test
    void invalidCartQuantityIsRejected()
            throws Exception {

        ObjectNode request = cartRequest();

        request.put("quantity", 0);

        mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void excessiveCartQuantityIsRejected()
            throws Exception {

        ObjectNode request = cartRequest();

        request.put("quantity", 101);

        mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void inactiveProductCannotBeAddedToCart()
            throws Exception {

        ObjectNode request = cartRequest();

        request.put("productId", inactiveProductId);

        mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedOrderListingIsRejected()
            throws Exception {

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedOrderCreationIsRejected()
            throws Exception {

        mockMvc.perform(
                post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest().toString())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedCodOrderCreatesPendingPayment()
            throws Exception {

        Long orderId = createOrder(tokenA);

        var order = orderRepository.findById(orderId)
                .orElseThrow();

        assertEquals(customerA.getId(), order.getCustomerId());

        assertEquals(
                "PENDING",
                order.getPaymentStatus()
        );

        assertEquals(
                160.00,
                order.getTotalAmount(),
                0.001
        );

        var payments = paymentRepository.findByOrderKey(
                order.getOrderKey()
        );

        assertEquals(1, payments.size());

        assertEquals(
                "PENDING",
                payments.getFirst().getStatus()
        );

        assertEquals(
                0,
                new BigDecimal("160.00").compareTo(
                        payments.getFirst().getAmount()
                )
        );
    }

    @Test
    void orderCreationIgnoresForgedIdentityAndPaymentFields()
            throws Exception {

        ObjectNode request = orderRequest();

        request.put("customerName", customerB.getName());
        request.put("phone", customerB.getPhone());
        request.put("customerId", customerB.getId());
        request.put("paymentStatus", "PAID");
        request.put("transactionId", "forged-transaction");
        request.put("orderKey", "guest_cart");

        String response = mockMvc.perform(
                post("/api/orders")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long orderId = objectMapper.readTree(response)
                .get("id").asLong();

        var order = orderRepository.findById(orderId)
                .orElseThrow();

        assertEquals(customerA.getId(), order.getCustomerId());

        assertEquals(
                customerA.getName(),
                order.getCustomerName()
        );

        assertEquals(
                customerA.getPhone(),
                order.getCustomerPhone()
        );

        assertEquals("PENDING", order.getPaymentStatus());

        assertNull(order.getTransactionId());

        assertTrue(
                order.getOrderKey().matches(
                        "^ORD-[0-9a-f]{8}-[0-9a-f]{4}-"
                                + "[0-9a-f]{4}-[0-9a-f]{4}-"
                                + "[0-9a-f]{12}$"
                )
        );
    }

    @Test
    void customerCanListOnlyOwnOrders()
            throws Exception {

        Long orderA = createOrder(tokenA);
        Long orderB = createOrder(tokenB);

        assertNotEquals(orderA, orderB);

        mockMvc.perform(
                get("/api/orders")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(orderA))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCanViewOwnOrderDetails()
            throws Exception {

        Long orderId = createOrder(tokenA);

        mockMvc.perform(
                get("/api/orders/{id}", orderId)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId))
                .andExpect(jsonPath("$.totalAmount").value(160.00))
                .andExpect(jsonPath("$.subtotal").value(120.00))
                .andExpect(jsonPath("$.deliveryCharges").value(40.00))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void customerCannotViewAnotherCustomersOrder()
            throws Exception {

        Long orderId = createOrder(tokenB);

        mockMvc.perform(
                get("/api/orders/{id}", orderId)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error")
                        .value("Resource not found."));
    }

    @Test
    void customerCanListOrdersByOwnVerifiedPhone()
            throws Exception {

        Long orderId = createOrder(tokenA);

        mockMvc.perform(
                get("/api/orders/customer/{phone}", PHONE_A)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(orderId));
    }

    @Test
    void customerCannotListOrdersByAnotherPhone()
            throws Exception {

        createOrder(tokenB);

        mockMvc.perform(
                get("/api/orders/customer/{phone}", PHONE_B)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden());
    }

    @Test
    void manipulatedOrderTotalIsRejected()
            throws Exception {

        ObjectNode request = orderRequest();

        request.put("totalAmount", 1.00);

        mockMvc.perform(
                post("/api/orders")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isConflict());

        assertTrue(
                orderRepository.findByCustomerIdOrderByIdDesc(
                        customerA.getId()
                ).isEmpty()
        );
    }

    @Test
    void manipulatedOrderItemPriceIsRejected()
            throws Exception {

        ObjectNode request = orderRequest();

        ((ObjectNode) request.get("items").get(0))
                .put("price", 0.01);

        mockMvc.perform(
                post("/api/orders")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isConflict());

        assertTrue(
                orderRepository.findByCustomerIdOrderByIdDesc(
                        customerA.getId()
                ).isEmpty()
        );
    }

    @Test
    void invalidOrderQuantityIsRejected()
            throws Exception {

        ObjectNode request = orderRequest();

        ((ObjectNode) request.get("items").get(0))
                .put("quantity", 0);

        mockMvc.perform(
                post("/api/orders")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerCannotModifyOrderStatus()
            throws Exception {

        Long orderId = createOrder(tokenA);

        mockMvc.perform(
                put("/api/orders/{id}/status", orderId)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"Delivered"}
                                """)
        )
                .andExpect(status().isForbidden());

        assertEquals(
                "PLACED",
                orderRepository.findById(orderId)
                        .orElseThrow()
                        .getStatus()
        );
    }

    @Test
    void customerCannotModifyExistingOrder()
            throws Exception {

        Long orderId = createOrder(tokenA);

        mockMvc.perform(
                put("/api/orders/{id}", orderId)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"totalAmount":1,"paymentStatus":"PAID"}
                                """)
        )
                .andExpect(status().isForbidden());

        var order = orderRepository.findById(orderId)
                .orElseThrow();

        assertEquals("PENDING", order.getPaymentStatus());

        assertEquals(
                160.00,
                order.getTotalAmount(),
                0.001
        );
    }

    @Test
    void revokedJwtCannotAccessOrders()
            throws Exception {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET token_version = token_version + 1
                WHERE id = ?
                """,
                customerA.getId()
        );

        mockMvc.perform(
                get("/api/orders")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());
    }


    @Test
    void concurrentCartAdditionsPreserveQuantity()
            throws Exception {

        var executor =
                java.util.concurrent.Executors
                        .newFixedThreadPool(2);

        var ready =
                new java.util.concurrent.CountDownLatch(2);

        var start =
                new java.util.concurrent.CountDownLatch(1);

        java.util.concurrent.Callable<Long> addItem = () -> {

            ready.countDown();

            if (!start.await(
                    10,
                    java.util.concurrent.TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrent start timed out."
                );
            }

            return createCartItem(tokenA);
        };

        try {

            var first = executor.submit(addItem);
            var second = executor.submit(addItem);

            assertTrue(
                    ready.await(
                            10,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );

            start.countDown();

            Long firstId = first.get(
                    30,
                    java.util.concurrent.TimeUnit.SECONDS
            );

            Long secondId = second.get(
                    30,
                    java.util.concurrent.TimeUnit.SECONDS
            );

            assertEquals(firstId, secondId);

            assertEquals(
                    1L,
                    cartItemRepository.countByCustomerId(
                            customerA.getId()
                    )
            );

            assertEquals(
                    4,
                    cartItemRepository.findById(firstId)
                            .orElseThrow()
                            .getQuantity()
            );

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30,
                            java.util.concurrent.TimeUnit.SECONDS
                    ),
                    "Concurrent workers did not terminate."
            );
        }
    }

    @Test
    void historicalCartWithoutOwnershipRemainsInaccessible()
            throws Exception {

        Long legacyId = jdbcTemplate.queryForObject(
                """
                INSERT INTO public.cart_items
                (cart_key, product_id, product_name,
                 pack_size, price, quantity, customer_id)
                VALUES (?, ?, ?, ?, ?, ?, NULL)
                RETURNING id
                """,
                Long.class,
                customerA.getId(),
                productId,
                productName,
                "1 L",
                new BigDecimal("60.00"),
                2
        );

        try {

            mockMvc.perform(
                    get("/api/cart/{key}", customerA.getId())
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));

            mockMvc.perform(
                    put("/api/cart/{id}", legacyId)
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"quantity":5}
                                    """)
            )
                    .andExpect(status().isNotFound());

            mockMvc.perform(
                    delete("/api/cart/{id}", legacyId)
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isNotFound());

            mockMvc.perform(
                    delete(
                            "/api/cart/clear/{key}",
                            customerA.getId()
                    )
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isOk());

            assertEquals(
                    2,
                    cartItemRepository.findById(legacyId)
                            .orElseThrow()
                            .getQuantity()
            );

        } finally {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.cart_items
                    WHERE id = ?
                      AND customer_id IS NULL
                    """,
                    legacyId
            );
        }
    }

    @Test
    void historicalOrderWithoutOwnershipRemainsInaccessible()
            throws Exception {

        String legacyKey =
                "LEGACY-TEST-" + UUID.randomUUID();

        Long legacyId = jdbcTemplate.queryForObject(
                """
                INSERT INTO public.orders
                (order_key, customer_name, customer_phone,
                 delivery_address, order_date, status,
                 payment_method, payment_status,
                 total_amount, customer_id)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP,
                        'PLACED', 'Cash on Delivery',
                        'PENDING', 160.00, NULL)
                RETURNING id
                """,
                Long.class,
                legacyKey,
                customerA.getName(),
                customerA.getPhone(),
                "Historical Test Address"
        );

        try {

            mockMvc.perform(
                    get("/api/orders")
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));

            mockMvc.perform(
                    get("/api/orders/{id}", legacyId)
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isNotFound());

            mockMvc.perform(
                    get(
                            "/api/orders/customer/{phone}",
                            PHONE_A
                    )
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));

            assertTrue(orderRepository.existsById(legacyId));

        } finally {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.orders
                    WHERE id = ?
                      AND order_key = ?
                      AND customer_id IS NULL
                    """,
                    legacyId,
                    legacyKey
            );
        }
    }

    private long countCheckoutRows(String table) {

        if (!java.util.Set.of(
                "orders",
                "order_items",
                "payments"
        ).contains(table)) {

            throw new IllegalArgumentException(
                    "Unexpected checkout table."
            );
        }

        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public." + table,
                Long.class
        );
    }

    private void verifyCheckoutRollback(String table)
            throws Exception {

        if (!java.util.Set.of(
                "order_items",
                "payments"
        ).contains(table)) {

            throw new IllegalArgumentException(
                    "Unexpected rollback test table."
            );
        }

        long ordersBefore = countCheckoutRows("orders");

        long itemsBefore = countCheckoutRows("order_items");

        long paymentsBefore = countCheckoutRows("payments");

        String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");

        String functionName =
                "test_checkout_failure_" + suffix;

        String triggerName =
                "test_checkout_trigger_" + suffix;

        boolean functionCreated = false;
        boolean triggerCreated = false;

        try {

            jdbcTemplate.execute(
                    """
                    CREATE FUNCTION public.%s()
                    RETURNS trigger
                    LANGUAGE plpgsql
                    AS $$
                    BEGIN
                        RAISE EXCEPTION
                            'Intentional checkout rollback test'
                            USING ERRCODE = 'P0001';
                    END;
                    $$
                    """.formatted(functionName)
            );

            functionCreated = true;

            jdbcTemplate.execute(
                    """
                    CREATE TRIGGER %s
                    BEFORE INSERT ON public.%s
                    FOR EACH ROW
                    EXECUTE FUNCTION public.%s()
                    """.formatted(
                            triggerName,
                            table,
                            functionName
                    )
            );

            triggerCreated = true;

            var failure = assertThrows(
                    jakarta.servlet.ServletException.class,
                    () -> createOrder(tokenA)
            );

            Throwable cause = failure;

            boolean expectedDatabaseFailure = false;

            while (cause != null) {

                if (cause instanceof java.sql.SQLException sql
                        && "P0001".equals(sql.getSQLState())) {

                    expectedDatabaseFailure = true;
                    break;
                }

                cause = cause.getCause();
            }

            assertTrue(
                    expectedDatabaseFailure,
                    "Expected intentional database insertion failure."
            );

            assertEquals(
                    ordersBefore,
                    countCheckoutRows("orders")
            );

            assertEquals(
                    itemsBefore,
                    countCheckoutRows("order_items")
            );

            assertEquals(
                    paymentsBefore,
                    countCheckoutRows("payments")
            );

            assertTrue(
                    orderRepository.findByCustomerIdOrderByIdDesc(
                            customerA.getId()
                    ).isEmpty()
            );

        } finally {

            if (triggerCreated) {

                jdbcTemplate.execute(
                        "DROP TRIGGER " + triggerName
                                + " ON public." + table
                );
            }

            if (functionCreated) {

                jdbcTemplate.execute(
                        "DROP FUNCTION public."
                                + functionName + "()"
                );
            }
        }

        Long recoveredOrderId = createOrder(tokenA);

        assertNotNull(recoveredOrderId);

        assertEquals(
                ordersBefore + 1,
                countCheckoutRows("orders")
        );

        assertEquals(
                itemsBefore + 1,
                countCheckoutRows("order_items")
        );

        assertEquals(
                paymentsBefore + 1,
                countCheckoutRows("payments")
        );
    }

    @Test
    void authenticatedCheckoutRollsBackOnOrderItemFailure()
            throws Exception {

        verifyCheckoutRollback("order_items");
    }

    @Test
    void authenticatedCheckoutRollsBackOnPaymentFailure()
            throws Exception {

        verifyCheckoutRollback("payments");
    }

    private void revokeCustomerAToken() {

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET token_version = token_version + 1
                        WHERE id = ?
                        """,
                        customerA.getId()
                )
        );
    }

    @Test
    void revokedJwtCannotCreateCartItem()
            throws Exception {

        revokeCustomerAToken();

        mockMvc.perform(
                post("/api/cart")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cartRequest().toString())
        )
                .andExpect(status().isUnauthorized());

        assertEquals(
                0L,
                cartItemRepository.countByCustomerId(
                        customerA.getId()
                )
        );
    }

    @Test
    void revokedJwtCannotModifyOrDeleteCartItems()
            throws Exception {

        Long itemId = createCartItem(tokenA);

        revokeCustomerAToken();

        mockMvc.perform(
                put("/api/cart/{id}", itemId)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity":10}
                                """)
        )
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                delete("/api/cart/{id}", itemId)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                delete(
                        "/api/cart/clear/{key}",
                        customerA.getId()
                )
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());

        assertEquals(
                2,
                cartItemRepository.findById(itemId)
                        .orElseThrow()
                        .getQuantity()
        );
    }

    @Test
    void revokedJwtCannotCreateOrder()
            throws Exception {

        revokeCustomerAToken();

        mockMvc.perform(
                post("/api/orders")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest().toString())
        )
                .andExpect(status().isUnauthorized());

        assertTrue(
                orderRepository.findByCustomerIdOrderByIdDesc(
                        customerA.getId()
                ).isEmpty()
        );
    }
}
