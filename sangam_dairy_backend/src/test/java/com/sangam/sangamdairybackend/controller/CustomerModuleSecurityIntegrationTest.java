package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerModuleSecurityIntegrationTest {

    private static final String PHONE_A = "9000000110";
    private static final String PHONE_B = "9000000111";

    private static final ZoneId BUSINESS_ZONE =
            ZoneId.of("Asia/Kolkata");

    private static final List<String> MODULE_PATHS = List.of(
            "/api/wallet",
            "/api/subscriptions",
            "/api/referrals",
            "/api/referral",
            "/api/notifications"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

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

    private final List<Runnable> historicalCleanup =
            new ArrayList<>();

    @BeforeEach
    void setUp() {

        customerA = null;
        customerB = null;
        productId = null;
        inactiveProductId = null;

        historicalCleanup.clear();

        assertTrue(
                customerRepository.findByPhone(PHONE_A).isEmpty()
        );

        assertTrue(
                customerRepository.findByPhone(PHONE_B).isEmpty()
        );

        customerA = createCustomer(PHONE_A);
        customerB = createCustomer(PHONE_B);

        tokenA = jwtService.generateToken(customerA);
        tokenB = jwtService.generateToken(customerB);

        productName =
                "Module Test Product " + UUID.randomUUID();

        productId = createProduct(productName, true);

        inactiveProductId = createProduct(
                "Inactive Module Product " + UUID.randomUUID(),
                false
        );
    }

    private Customer createCustomer(String phone) {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer customer = new Customer();

        customer.setName("Customer Module Integration Test");
        customer.setPhone(phone);

        customer.setEmail(
                "module-test-" + UUID.randomUUID()
                        + "@example.test"
        );

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "ModuleTestPassword@2026"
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

        for (Runnable cleanup : historicalCleanup) {
            cleanup.run();
        }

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

        String id = customer.getId();

        jdbcTemplate.update(
                "DELETE FROM public.wallet_transactions WHERE customer_id = ?",
                id
        );

        jdbcTemplate.update(
                "DELETE FROM public.subscriptions WHERE customer_id = ?",
                id
        );

        jdbcTemplate.update(
                "DELETE FROM public.referrals WHERE referrer_customer_id = ?",
                id
        );

        jdbcTemplate.update(
                "DELETE FROM public.notifications WHERE customer_id = ?",
                id
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.customers
                WHERE id = ? AND phone = ? AND email = ?
                """,
                id,
                customer.getPhone(),
                customer.getEmail()
        );
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private ObjectNode subscriptionRequest() {

        ObjectNode request = objectMapper.createObjectNode();

        request.put("productId", productId);
        request.put("packSize", "1 L");
        request.put("quantity", 2);
        request.put("frequency", "DAILY");

        request.put(
                "startDate",
                LocalDateTime.now(BUSINESS_ZONE)
                        .plusDays(1)
                        .withNano(0)
                        .toString()
        );

        return request;
    }

    private Long createSubscription(String token)
            throws Exception {

        String response = mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(subscriptionRequest().toString())
        )
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response)
                .get("id").asLong();
    }

    private Long insertWallet(
            Customer customer,
            boolean owned) {

        Long id = jdbcTemplate.queryForObject(
                """
                INSERT INTO public.wallet_transactions
                (customer_key, description, type, amount,
                 loyalty_points, created_at, customer_id)
                VALUES (?, ?, 'CREDIT', 100.00,
                        10, CURRENT_TIMESTAMP, ?)
                RETURNING id
                """,
                Long.class,
                customer.getId(),
                "Integration Test Wallet",
                owned ? customer.getId() : null
        );

        if (!owned) {
            historicalCleanup.add(() ->
                    jdbcTemplate.update(
                            """
                            DELETE FROM public.wallet_transactions
                            WHERE id = ? AND customer_id IS NULL
                            """,
                            id
                    )
            );
        }

        return id;
    }

    private Long insertReferral(
            Customer customer,
            boolean owned) {

        Long id = jdbcTemplate.queryForObject(
                """
                INSERT INTO public.referrals
                (referrer_key, referral_code, referee_email,
                 status, created_at, referrer_customer_id)
                VALUES (?, ?, ?, 'PENDING',
                        CURRENT_TIMESTAMP, ?)
                RETURNING id
                """,
                Long.class,
                customer.getId(),
                "TEST-" + UUID.randomUUID(),
                "private-referee@example.test",
                owned ? customer.getId() : null
        );

        if (!owned) {
            historicalCleanup.add(() ->
                    jdbcTemplate.update(
                            """
                            DELETE FROM public.referrals
                            WHERE id = ?
                              AND referrer_customer_id IS NULL
                            """,
                            id
                    )
            );
        }

        return id;
    }

    private Long insertNotification(
            Customer customer,
            boolean owned) {

        Long id = jdbcTemplate.queryForObject(
                """
                INSERT INTO public.notifications
                (customer_key, title, message,
                 read_status, created_at, customer_id)
                VALUES (?, 'Test Notification',
                        'Integration test message',
                        FALSE, CURRENT_TIMESTAMP, ?)
                RETURNING id
                """,
                Long.class,
                customer.getId(),
                owned ? customer.getId() : null
        );

        if (!owned) {
            historicalCleanup.add(() ->
                    jdbcTemplate.update(
                            """
                            DELETE FROM public.notifications
                            WHERE id = ? AND customer_id IS NULL
                            """,
                            id
                    )
            );
        }

        return id;
    }

    private String subscriptionStatus(Long id) {

        return jdbcTemplate.queryForObject(
                "SELECT status FROM public.subscriptions WHERE id = ?",
                String.class,
                id
        );
    }

    private void revokeTokenA() {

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
    void unauthenticatedModuleReadsAreRejected()
            throws Exception {

        for (String path : MODULE_PATHS) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void invalidJwtIsRejectedByAllModules()
            throws Exception {

        for (String path : MODULE_PATHS) {

            mockMvc.perform(
                    get(path)
                            .header(
                                    "Authorization",
                                    "Bearer invalid-token"
                            )
            ).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void revokedJwtIsRejectedByAllModules()
            throws Exception {

        revokeTokenA();

        for (String path : MODULE_PATHS) {

            mockMvc.perform(
                    get(path)
                            .header("Authorization", bearer(tokenA))
            ).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void crossCustomerPathKeysAreRejected()
            throws Exception {

        for (String path : MODULE_PATHS) {

            mockMvc.perform(
                    get(path + "/{key}", customerB.getId())
                            .header("Authorization", bearer(tokenA))
            ).andExpect(status().isForbidden());
        }
    }

    @Test
    void crossCustomerQueryKeysAreRejected()
            throws Exception {

        for (String path : MODULE_PATHS) {

            String parameter =
                    path.startsWith("/api/referral")
                            ? "referrerKey"
                            : "customerKey";

            mockMvc.perform(
                    get(path)
                            .param(parameter, customerB.getId())
                            .header("Authorization", bearer(tokenA))
            ).andExpect(status().isForbidden());
        }
    }

    @Test
    void customerCanReadOnlyOwnWallet()
            throws Exception {

        Long ownId = insertWallet(customerA, true);

        insertWallet(customerB, true);
        insertWallet(customerA, false);

        mockMvc.perform(
                get("/api/wallet")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownId))
                .andExpect(jsonPath("$[0].amount").value(100.00))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void walletCreationAndMutationAreDenied()
            throws Exception {

        mockMvc.perform(
                post("/api/wallet")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":100000,"type":"CREDIT",
                                 "loyaltyPoints":50000}
                                """)
        ).andExpect(status().isForbidden());

        mockMvc.perform(
                post("/api/wallet/{key}", customerA.getId())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        ).andExpect(status().isForbidden());

        Long id = insertWallet(customerA, true);

        mockMvc.perform(
                put("/api/wallet/{id}", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":99999}
                                """)
        ).andExpect(status().isForbidden());

        mockMvc.perform(
                delete("/api/wallet/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());
    }

    @Test
    void customerCanReadOnlyOwnReferrals()
            throws Exception {

        Long ownId = insertReferral(customerA, true);

        insertReferral(customerB, true);
        insertReferral(customerA, false);

        for (String path : List.of(
                "/api/referrals", "/api/referral")) {

            mockMvc.perform(
                    get(path)
                            .header("Authorization", bearer(tokenA))
            )
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(ownId))
                    .andExpect(jsonPath(
                            "$[0].refereeEmail"
                    ).doesNotExist())
                    .andExpect(header().string(
                            "Cache-Control", "no-store"
                    ));
        }
    }

    @Test
    void referralCreationIsDenied()
            throws Exception {

        for (String path : List.of(
                "/api/referrals", "/api/referral")) {

            mockMvc.perform(
                    post(path)
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"status":"SUCCESS",
                                     "referralCode":"FORGED"}
                                    """)
            ).andExpect(status().isForbidden());

            mockMvc.perform(
                    post(path + "/{key}", customerA.getId())
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}")
            ).andExpect(status().isForbidden());
        }
    }

    @Test
    void customerCanReadOnlyOwnNotifications()
            throws Exception {

        Long ownId = insertNotification(customerA, true);

        insertNotification(customerB, true);
        insertNotification(customerA, false);

        mockMvc.perform(
                get("/api/notifications")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownId))
                .andExpect(jsonPath("$[0].readStatus").value(false))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void notificationCreationIsDenied()
            throws Exception {

        mockMvc.perform(
                post("/api/notifications")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Forged Notification",
                                 "message":"Unauthorized"}
                                """)
        ).andExpect(status().isForbidden());
    }

    @Test
    void customerCanMarkOwnNotificationAsRead()
            throws Exception {

        Long id = insertNotification(customerA, true);

        mockMvc.perform(
                patch("/api/notifications/{id}/read", id)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readStatus").value(true));

        assertEquals(
                Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        """
                        SELECT read_status
                        FROM public.notifications WHERE id = ?
                        """,
                        Boolean.class,
                        id
                )
        );
    }

    @Test
    void customerCannotReadOrDeleteAnotherNotification()
            throws Exception {

        Long id = insertNotification(customerB, true);

        mockMvc.perform(
                patch("/api/notifications/{id}/read", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());

        mockMvc.perform(
                delete("/api/notifications/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());

        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        """
                        SELECT read_status
                        FROM public.notifications WHERE id = ?
                        """,
                        Boolean.class,
                        id
                )
        );
    }

    @Test
    void customerCanDeleteOwnNotification()
            throws Exception {

        Long id = insertNotification(customerA, true);

        mockMvc.perform(
                delete("/api/notifications/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNoContent());

        assertEquals(
                0L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM public.notifications WHERE id = ?
                        """,
                        Long.class,
                        id
                )
        );
    }

    @Test
    void historicalNotificationCannotBeModified()
            throws Exception {

        Long id = insertNotification(customerA, false);

        mockMvc.perform(
                patch("/api/notifications/{id}/read", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());

        mockMvc.perform(
                delete("/api/notifications/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedSubscriptionCreationIsRejected()
            throws Exception {

        mockMvc.perform(
                post("/api/subscriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(subscriptionRequest().toString())
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void subscriptionUsesServerControlledValues()
            throws Exception {

        ObjectNode request = subscriptionRequest();

        request.put("price", 0.01);
        request.put("productName", "Forged Product");
        request.put("status", "CANCELLED");
        request.put("customerId", customerB.getId());

        String response = mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(60.00))
                .andExpect(jsonPath("$.productName").value(productName))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long id = objectMapper.readTree(response)
                .get("id").asLong();

        assertEquals(
                customerA.getId(),
                jdbcTemplate.queryForObject(
                        """
                        SELECT customer_id
                        FROM public.subscriptions WHERE id = ?
                        """,
                        String.class,
                        id
                )
        );
    }

    @Test
    void customerCannotCreateSubscriptionForAnotherCustomer()
            throws Exception {

        ObjectNode request = subscriptionRequest();

        request.put("customerKey", customerB.getId());

        mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isForbidden());
    }

    @Test
    void customerCanListOnlyOwnSubscriptions()
            throws Exception {

        Long ownId = createSubscription(tokenA);

        createSubscription(tokenB);

        mockMvc.perform(
                get("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownId));
    }

    @Test
    void invalidSubscriptionQuantitiesAreRejected()
            throws Exception {

        for (int quantity : new int[]{0, -1, 101}) {

            ObjectNode request = subscriptionRequest();

            request.put("quantity", quantity);

            mockMvc.perform(
                    post("/api/subscriptions")
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request.toString())
            ).andExpect(status().isBadRequest());
        }
    }

    @Test
    void invalidFrequencyIsRejected()
            throws Exception {

        ObjectNode request = subscriptionRequest();

        request.put("frequency", "INVALID");

        mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isBadRequest());
    }

    @Test
    void pastStartDateIsRejected()
            throws Exception {

        ObjectNode request = subscriptionRequest();

        request.put(
                "startDate",
                LocalDateTime.now(BUSINESS_ZONE)
                        .minusDays(1)
                        .toString()
        );

        mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isBadRequest());
    }

    @Test
    void invalidPackSizeIsRejected()
            throws Exception {

        ObjectNode request = subscriptionRequest();

        request.put("packSize", "INVALID-PACK");

        mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isBadRequest());
    }

    @Test
    void inactiveProductIsRejected()
            throws Exception {

        ObjectNode request = subscriptionRequest();

        request.put("productId", inactiveProductId);

        mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isNotFound());
    }

    @Test
    void customerCanPauseAndResumeSubscription()
            throws Exception {

        Long id = createSubscription(tokenA);

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"PAUSED"}
                                """)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertEquals("ACTIVE", subscriptionStatus(id));
    }

    @Test
    void cancellationPreservesSubscriptionHistory()
            throws Exception {

        Long id = createSubscription(tokenA);

        mockMvc.perform(
                delete("/api/subscriptions/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNoContent());

        assertEquals("CANCELLED", subscriptionStatus(id));

        mockMvc.perform(
                get("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status")
                        .value("CANCELLED"));
    }

    @Test
    void cancelledSubscriptionCannotBeReactivated()
            throws Exception {

        Long id = createSubscription(tokenA);

        mockMvc.perform(
                delete("/api/subscriptions/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNoContent());

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """)
        ).andExpect(status().isConflict());

        assertEquals("CANCELLED", subscriptionStatus(id));
    }

    @Test
    void customerCannotModifyAnotherSubscription()
            throws Exception {

        Long id = createSubscription(tokenB);

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"PAUSED"}
                                """)
        ).andExpect(status().isNotFound());

        mockMvc.perform(
                delete("/api/subscriptions/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());

        assertEquals("ACTIVE", subscriptionStatus(id));
    }

    @Test
    void changedProductPricePreventsSubscriptionResume()
            throws Exception {

        Long id = createSubscription(tokenA);

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"PAUSED"}
                                """)
        ).andExpect(status().isOk());

        jdbcTemplate.update(
                "UPDATE public.products SET price = ? WHERE id = ?",
                75.00,
                productId
        );

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """)
        ).andExpect(status().isConflict());

        assertEquals("PAUSED", subscriptionStatus(id));
    }

    @Test
    void inactiveProductPreventsSubscriptionResume()
            throws Exception {

        Long id = createSubscription(tokenA);

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"PAUSED"}
                                """)
        ).andExpect(status().isOk());

        jdbcTemplate.update(
                "UPDATE public.products SET active = FALSE WHERE id = ?",
                productId
        );

        mockMvc.perform(
                patch("/api/subscriptions/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """)
        ).andExpect(status().isNotFound());

        assertEquals("PAUSED", subscriptionStatus(id));
    }

    @Test
    void revokedJwtCannotModifyModules()
            throws Exception {

        Long subscriptionId = createSubscription(tokenA);

        Long notificationId =
                insertNotification(customerA, true);

        revokeTokenA();

        mockMvc.perform(
                post("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(subscriptionRequest().toString())
        ).andExpect(status().isUnauthorized());

        mockMvc.perform(
                delete("/api/subscriptions/{id}", subscriptionId)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isUnauthorized());

        mockMvc.perform(
                patch("/api/notifications/{id}/read", notificationId)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isUnauthorized());

        mockMvc.perform(
                delete("/api/notifications/{id}", notificationId)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isUnauthorized());

        assertEquals("ACTIVE", subscriptionStatus(subscriptionId));
    }

    @Test
    void historicalSubscriptionRemainsInaccessible()
            throws Exception {

        Long id = createSubscription(tokenA);

        historicalCleanup.add(() ->
                jdbcTemplate.update(
                        """
                        DELETE FROM public.subscriptions
                        WHERE id = ? AND customer_id IS NULL
                        """,
                        id
                )
        );

        jdbcTemplate.update(
                """
                UPDATE public.subscriptions
                SET customer_id = NULL
                WHERE id = ? AND customer_id = ?
                """,
                id,
                customerA.getId()
        );

        mockMvc.perform(
                get("/api/subscriptions")
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(
                delete("/api/subscriptions/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());

        assertEquals("ACTIVE", subscriptionStatus(id));
    }

    @Test
    void databaseRejectsMismatchedWalletOwnership() {

        Long id = insertWallet(customerA, true);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.wallet_transactions
                        SET customer_key = ?
                        WHERE id = ?
                        """,
                        customerB.getId(),
                        id
                )
        );
    }

    @Test
    void databaseRejectsInvalidWalletAmounts() {

        Long id = insertWallet(customerA, true);

        for (String amount : List.of("0", "-1", "NaN")) {

            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> jdbcTemplate.update(
                            """
                            UPDATE public.wallet_transactions
                            SET amount = CAST(? AS numeric)
                            WHERE id = ?
                            """,
                            amount,
                            id
                    )
            );
        }
    }

    @Test
    void databaseRejectsInvalidSubscriptionPack()
            throws Exception {

        Long id = createSubscription(tokenA);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.subscriptions
                        SET pack_size = NULL WHERE id = ?
                        """,
                        id
                )
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.subscriptions
                        SET pack_size = ' ' WHERE id = ?
                        """,
                        id
                )
        );
    }

    @Test
    void databaseRejectsInvalidSubscriptionQuantity()
            throws Exception {

        Long id = createSubscription(tokenA);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.subscriptions
                        SET quantity = 101 WHERE id = ?
                        """,
                        id
                )
        );
    }

    @Test
    void databaseRejectsMismatchedReferralOwnership() {

        Long id = insertReferral(customerA, true);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.referrals
                        SET referrer_key = ? WHERE id = ?
                        """,
                        customerB.getId(),
                        id
                )
        );
    }

    @Test
    void databaseRejectsMismatchedNotificationOwnership() {

        Long id = insertNotification(customerA, true);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.notifications
                        SET customer_key = ? WHERE id = ?
                        """,
                        customerB.getId(),
                        id
                )
        );
    }

    @Test
    void databaseRejectsNonexistentCustomerOwnership() {

        Long id = insertNotification(customerA, true);

        String nonexistentId = UUID.randomUUID().toString();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.notifications
                        SET customer_id = ?, customer_key = ?
                        WHERE id = ?
                        """,
                        nonexistentId,
                        nonexistentId,
                        id
                )
        );
    }
}