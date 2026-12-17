package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.Payment;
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
class PaymentControllerIntegrationTest {

    private static final String PHONE_A = "9000000108";
    private static final String PHONE_B = "9000000109";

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
                "Payment Security Test Customer A",
                PHONE_A
        );

        customerB = createCustomer(
                "Payment Security Test Customer B",
                PHONE_B
        );

        tokenA = jwtService.generateToken(customerA);
        tokenB = jwtService.generateToken(customerB);

        productName =
                "Payment Security Test Product " + UUID.randomUUID();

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
                "payment-security-test-" + UUID.randomUUID()
                        + "@example.test"
        );

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "PaymentSecurityTestPassword@2026"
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
                WHERE order_id IN (
                    SELECT id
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


    private Payment createPaymentFixture(String token)
            throws Exception {

        Long orderId = createOrder(token);

        return paymentRepository.findByOrderId(orderId)
                .orElseThrow();
    }

    private void assertPendingPayment(Payment payment) {

        Payment saved = paymentRepository
                .findById(payment.getId())
                .orElseThrow();

        assertEquals("PENDING", saved.getStatus());

        assertNull(saved.getTransactionId());

        assertEquals(
                0,
                new BigDecimal("160.00")
                        .compareTo(saved.getAmount())
        );

        var order = orderRepository
                .findById(saved.getOrderId())
                .orElseThrow();

        assertEquals("PENDING", order.getPaymentStatus());

        assertNull(order.getTransactionId());
    }

    @Test
    void codOrderCreatesExplicitlyLinkedPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertNotNull(payment.getOrderId());

        var order = orderRepository
                .findById(payment.getOrderId())
                .orElseThrow();

        assertEquals(customerA.getId(), order.getCustomerId());

        assertEquals(order.getOrderKey(), payment.getOrderKey());

        assertEquals(
                "Cash on Delivery",
                payment.getPaymentMethod()
        );

        assertTrue(
                payment.getPaymentReference().startsWith(
                        "PAY-" + order.getId() + "-"
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void customerCanRetrieveOwnPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                get("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.paymentReference")
                        .value(payment.getPaymentReference()))
                .andExpect(jsonPath("$.amount").value(160.00))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.orderId").doesNotExist());
    }

    @Test
    void customerCanRetrieveOwnOrderPayments()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                get("/api/payments/order/{key}",
                        payment.getOrderKey())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].paymentReference")
                        .value(payment.getPaymentReference()));
    }

    @Test
    void ownOrderDetailsContainLinkedPaymentReference()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                get("/api/orders/{id}", payment.getOrderId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentReference")
                        .value(payment.getPaymentReference()));
    }

    @Test
    void unauthenticatedPaymentAccessIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                get("/api/payments/{reference}",
                        payment.getPaymentReference())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedOrderPaymentAccessIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                get("/api/payments/order/{key}",
                        payment.getOrderKey())
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtCannotAccessPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                get("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header(
                                "Authorization",
                                "Bearer invalid-token"
                        )
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void revokedJwtCannotAccessPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET token_version = token_version + 1
                WHERE id = ?
                """,
                customerA.getId()
        );

        mockMvc.perform(
                get("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get("/api/payments/order/{key}",
                        payment.getOrderKey())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCannotRetrieveAnotherCustomersPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenB);

        mockMvc.perform(
                get("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error")
                        .value("Resource not found."));
    }

    @Test
    void customerCannotRetrieveAnotherCustomersOrderPayments()
            throws Exception {

        Payment payment = createPaymentFixture(tokenB);

        mockMvc.perform(
                get("/api/payments/order/{key}",
                        payment.getOrderKey())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownPaymentReferenceReturnsNotFound()
            throws Exception {

        mockMvc.perform(
                get("/api/payments/{reference}",
                        "UNKNOWN-" + UUID.randomUUID())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownOrderKeyReturnsNotFound()
            throws Exception {

        mockMvc.perform(
                get("/api/payments/order/{key}",
                        "UNKNOWN-" + UUID.randomUUID())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void directPaymentCreationIsForbidden()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        ObjectNode request = objectMapper.createObjectNode();

        request.put("orderKey", payment.getOrderKey());
        request.put("paymentReference", "FORGED-" + UUID.randomUUID());
        request.put("amount", 0.01);
        request.put("paymentMethod", "Cash on Delivery");

        mockMvc.perform(
                post("/api/payments")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isForbidden());

        assertEquals(
                1,
                paymentRepository.findByOrderKey(
                        payment.getOrderKey()
                ).size()
        );

        assertPendingPayment(payment);
    }

    @Test
    void customerCannotMarkPaymentSuccessful()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                post("/api/payments/{reference}/success",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"transactionId":"FORGED-TRANSACTION"}
                                """)
        )
                .andExpect(status().isForbidden());

        assertPendingPayment(payment);
    }

    @Test
    void customerCannotMarkPaymentFailed()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                post("/api/payments/{reference}/failed",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isForbidden());

        assertPendingPayment(payment);
    }

    @Test
    void customerCannotUpdatePayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                put("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":0.01,"status":"PAID"}
                                """)
        )
                .andExpect(status().isForbidden());

        assertPendingPayment(payment);
    }

    @Test
    void customerCannotPatchPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                patch("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"PAID"}
                                """)
        )
                .andExpect(status().isForbidden());

        assertPendingPayment(payment);
    }

    @Test
    void customerCannotDeletePayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        mockMvc.perform(
                delete("/api/payments/{reference}",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isForbidden());

        assertPendingPayment(payment);
    }

    @Test
    void anotherCustomerCannotModifyPayment()
            throws Exception {

        Payment payment = createPaymentFixture(tokenB);

        mockMvc.perform(
                post("/api/payments/{reference}/success",
                        payment.getPaymentReference())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isForbidden());

        assertPendingPayment(payment);
    }

    @Test
    void manipulatedOrderAmountCannotCreatePayment()
            throws Exception {

        ObjectNode request = orderRequest();

        request.put("totalAmount", 0.01);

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
    void distinctOrdersHaveDistinctPaymentReferences()
            throws Exception {

        Payment first = createPaymentFixture(tokenA);
        Payment second = createPaymentFixture(tokenA);

        assertNotEquals(
                first.getOrderId(),
                second.getOrderId()
        );

        assertNotEquals(
                first.getPaymentReference(),
                second.getPaymentReference()
        );
    }


    private Long insertPayment(
            Long orderId,
            String orderKey,
            String reference,
            BigDecimal amount,
            String status) {

        return jdbcTemplate.queryForObject(
                """
                INSERT INTO public.payments
                (order_id, order_key, payment_reference,
                 amount, payment_method, status,
                 created_at, updated_at)
                VALUES (?, ?, ?, ?, 'Cash on Delivery', ?,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                RETURNING id
                """,
                Long.class,
                orderId,
                orderKey,
                reference,
                amount,
                status
        );
    }

    private void assertDatabaseRejection(
            String expectedSqlState,
            String expectedConstraint,
            org.junit.jupiter.api.function.Executable operation) {

        var exception = assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                operation
        );

        Throwable cause = exception;

        while (cause != null) {

            if (cause instanceof org.postgresql.util.PSQLException sql) {

                assertEquals(
                        expectedSqlState,
                        sql.getSQLState()
                );

                assertNotNull(sql.getServerErrorMessage());

                assertEquals(
                        expectedConstraint,
                        sql.getServerErrorMessage().getConstraint()
                );

                return;
            }

            cause = cause.getCause();
        }

        fail("Expected PostgreSQL constraint violation.");
    }

    @Test
    void historicalPaymentCannotBeRetrieved()
            throws Exception {

        Payment linked = createPaymentFixture(tokenA);

        String legacyReference =
                "LEGACY-PAY-" + UUID.randomUUID();

        Long legacyId = insertPayment(
                null,
                linked.getOrderKey(),
                legacyReference,
                new BigDecimal("160.00"),
                "SUCCESS"
        );

        try {

            mockMvc.perform(
                    get("/api/payments/{reference}",
                            legacyReference)
                            .header(
                                    "Authorization",
                                    bearer(tokenA)
                            )
            )
                    .andExpect(status().isNotFound());

            mockMvc.perform(
                    get("/api/payments/order/{key}",
                            linked.getOrderKey())
                            .header(
                                    "Authorization",
                                    bearer(tokenA)
                            )
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].paymentReference")
                            .value(linked.getPaymentReference()));

            mockMvc.perform(
                    get("/api/orders/{id}",
                            linked.getOrderId())
                            .header(
                                    "Authorization",
                                    bearer(tokenA)
                            )
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paymentReference")
                            .value(linked.getPaymentReference()));

            assertTrue(paymentRepository.existsById(legacyId));

        } finally {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.payments
                    WHERE id = ?
                      AND order_id IS NULL
                      AND payment_reference = ?
                    """,
                    legacyId,
                    legacyReference
            );
        }
    }

    @Test
    void duplicateLinkedPaymentForSameOrderIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23505",
                "uq_linked_payment_order",
                () -> insertPayment(
                        payment.getOrderId(),
                        payment.getOrderKey(),
                        "DUPLICATE-" + UUID.randomUUID(),
                        new BigDecimal("160.00"),
                        "PENDING"
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void duplicateLinkedPaymentReferenceIsRejected()
            throws Exception {

        Payment first = createPaymentFixture(tokenA);
        Payment second = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23505",
                "uq_linked_payment_reference",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET payment_reference = ?
                        WHERE id = ?
                        """,
                        first.getPaymentReference(),
                        second.getId()
                )
        );

        assertEquals(
                second.getPaymentReference(),
                paymentRepository.findById(second.getId())
                        .orElseThrow()
                        .getPaymentReference()
        );
    }

    @Test
    void paymentCannotReferenceNonexistentOrder()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertFalse(orderRepository.existsById(-1L));

        assertDatabaseRejection(
                "23503",
                "fk_payments_order",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET order_id = -1
                        WHERE id = ?
                        """,
                        payment.getId()
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void linkedOrderCannotBeDeletedWhilePaymentExists()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        // Remove only this test order's items so that the
        // payment foreign key is the constraint under test.

        jdbcTemplate.update(
                """
                DELETE FROM public.order_items
                WHERE order_id = ?
                """,
                payment.getOrderId()
        );

        assertDatabaseRejection(
                "23001",
                "fk_payments_order",
                () -> jdbcTemplate.update(
                        """
                        DELETE FROM public.orders
                        WHERE id = ?
                        """,
                        payment.getOrderId()
                )
        );

        assertTrue(
                orderRepository.existsById(payment.getOrderId())
        );
    }

    @Test
    void negativeLinkedPaymentAmountIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23514",
                "chk_linked_payment_amount",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET amount = -1.00
                        WHERE id = ?
                        """,
                        payment.getId()
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void zeroLinkedPaymentAmountIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23514",
                "chk_linked_payment_amount",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET amount = 0
                        WHERE id = ?
                        """,
                        payment.getId()
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void nanLinkedPaymentAmountIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23514",
                "chk_linked_payment_amount",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET amount = 'NaN'::numeric
                        WHERE id = ?
                        """,
                        payment.getId()
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void invalidLinkedPaymentStatusIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23514",
                "chk_linked_payment_status",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET status = 'INVALID'
                        WHERE id = ?
                        """,
                        payment.getId()
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void blankLinkedPaymentReferenceIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23514",
                "chk_linked_payment_reference",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.payments
                        SET payment_reference = '   '
                        WHERE id = ?
                        """,
                        payment.getId()
                )
        );

        assertPendingPayment(payment);
    }

    @Test
    void duplicateGeneratedOrderKeyIsRejected()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        assertDatabaseRejection(
                "23505",
                "uq_generated_order_key",
                () -> jdbcTemplate.update(
                        """
                        INSERT INTO public.orders
                        (order_key, customer_name, customer_phone,
                         delivery_address, order_date, status,
                         payment_method, payment_status,
                         total_amount, customer_id)
                        VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP,
                                'PLACED', 'Cash on Delivery',
                                'PENDING', 160.00, NULL)
                        """,
                        payment.getOrderKey(),
                        customerA.getName(),
                        customerA.getPhone(),
                        "Historical Test Address"
                )
        );
    }

    @Test
    void mismatchedPaymentOrderKeyIsNotExposed()
            throws Exception {

        Payment payment = createPaymentFixture(tokenA);

        try {

            jdbcTemplate.update(
                    """
                    UPDATE public.payments
                    SET order_key = ?
                    WHERE id = ?
                    """,
                    "MISMATCH-" + UUID.randomUUID(),
                    payment.getId()
            );

            mockMvc.perform(
                    get("/api/payments/{reference}",
                            payment.getPaymentReference())
                            .header(
                                    "Authorization",
                                    bearer(tokenA)
                            )
            )
                    .andExpect(status().isNotFound());

            mockMvc.perform(
                    get("/api/payments/order/{key}",
                            payment.getOrderKey())
                            .header(
                                    "Authorization",
                                    bearer(tokenA)
                            )
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));

        } finally {

            jdbcTemplate.update(
                    """
                    UPDATE public.payments
                    SET order_key = ?
                    WHERE id = ?
                    """,
                    payment.getOrderKey(),
                    payment.getId()
            );
        }
    }
}
