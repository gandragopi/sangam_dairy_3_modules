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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerSupportDeliverySecurityIntegrationTest {

    private static final String PHONE_A = "9000000120";
    private static final String PHONE_B = "9000000121";

    private static final String TICKETS =
            "/api/support/tickets";

    private static final String CHAT =
            "/api/support/chat";

    private static final String DELIVERIES =
            "/api/deliveries";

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

    @BeforeEach
    void setUp() {

        customerA = null;
        customerB = null;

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
    }

    private Customer createCustomer(String phone) {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer customer = new Customer();

        customer.setName("Support Delivery Integration Test");
        customer.setPhone(phone);

        customer.setEmail(
                "support-delivery-" + UUID.randomUUID()
                        + "@example.test"
        );

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "SupportDeliveryTest@2026"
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

    @AfterEach
    void cleanUp() {

        deleteCustomerFixture(customerA);
        deleteCustomerFixture(customerB);
    }

    private void deleteCustomerFixture(Customer customer) {

        if (customer == null || customer.getId() == null) {
            return;
        }

        String id = customer.getId();

        jdbcTemplate.update(
                """
                DELETE FROM public.support_ticket_audits
                WHERE ticket_id IN (
                    SELECT id FROM public.support_tickets
                    WHERE customer_id = ?
                       OR (customer_id IS NULL AND customer_key = ?)
                )
                """,
                id, id
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.support_messages
                WHERE customer_id = ?
                   OR (customer_id IS NULL AND customer_key = ?)
                """,
                id, id
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.support_tickets
                WHERE customer_id = ?
                   OR (customer_id IS NULL AND customer_key = ?)
                """,
                id, id
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.delivery_schedules
                WHERE customer_id = ?
                   OR (customer_id IS NULL AND customer_key = ?)
                """,
                id, id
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

    private ObjectNode ticketRequest() {

        ObjectNode request = objectMapper.createObjectNode();

        request.put("category", "GENERAL");
        request.put("subject", "Integration test ticket");
        request.put("description", "Integration test description");

        return request;
    }

    private ObjectNode messageRequest(String message) {

        ObjectNode request = objectMapper.createObjectNode();

        request.put("message", message);

        return request;
    }

    private Long createTicket(String token) throws Exception {

        String response = mockMvc.perform(
                post(TICKETS)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketRequest().toString())
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response)
                .get("id").asLong();
    }

    private Long insertDelivery(
            Customer customer,
            boolean owned) {

        return jdbcTemplate.queryForObject(
                """
                INSERT INTO public.delivery_schedules
                (customer_key, customer_id, delivery_date,
                 item_name, quantity, status)
                VALUES (?, ?, CURRENT_DATE,
                        'Integration Test Milk', 2, 'SCHEDULED')
                RETURNING id
                """,
                Long.class,
                customer.getId(),
                owned ? customer.getId() : null
        );
    }

    private Long insertHistoricalTicket(Customer customer) {

        return jdbcTemplate.queryForObject(
                """
                INSERT INTO public.support_tickets
                (customer_key, customer_id, category,
                 subject, description, status,
                 created_at, updated_at)
                VALUES (?, NULL, 'GENERAL',
                        'Historical ticket', 'Historical description',
                        'OPEN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                RETURNING id
                """,
                Long.class,
                customer.getId()
        );
    }

    private void insertHistoricalMessage(
            Customer customer,
            Long ticketId) {

        jdbcTemplate.update(
                """
                INSERT INTO public.support_messages
                (customer_key, customer_id, ticket_id,
                 message, sender, created_at)
                VALUES (?, NULL, ?, 'Historical message',
                        'CUSTOMER', CURRENT_TIMESTAMP)
                """,
                customer.getId(),
                ticketId
        );
    }

    @Test
    void unauthenticatedReadsAreRejected() throws Exception {

        for (String path : List.of(TICKETS, CHAT, DELIVERIES)) {

            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void unauthenticatedWritesAreRejected() throws Exception {

        mockMvc.perform(
                post(TICKETS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketRequest().toString())
        ).andExpect(status().isUnauthorized());

        mockMvc.perform(
                post(CHAT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageRequest("Test").toString())
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtIsRejected() throws Exception {

        for (String path : List.of(TICKETS, CHAT, DELIVERIES)) {

            mockMvc.perform(
                    get(path)
                            .header("Authorization", "Bearer invalid-token")
            ).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void revokedJwtIsRejected() throws Exception {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET token_version = token_version + 1
                WHERE id = ?
                """,
                customerA.getId()
        );

        for (String path : List.of(TICKETS, CHAT, DELIVERIES)) {

            mockMvc.perform(
                    get(path)
                            .header("Authorization", bearer(tokenA))
            ).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void customerCanCreateOwnTicket() throws Exception {

        Long id = createTicket(tokenA);

        assertEquals(
                customerA.getId(),
                jdbcTemplate.queryForObject(
                        """
                        SELECT customer_id FROM public.support_tickets
                        WHERE id = ?
                        """,
                        String.class,
                        id
                )
        );

        assertEquals(
                1L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*) FROM public.support_messages
                        WHERE ticket_id = ?
                          AND customer_id = ?
                          AND sender = 'CUSTOMER'
                        """,
                        Long.class,
                        id,
                        customerA.getId()
                )
        );
    }

    @Test
    void customerCannotCreateTicketForAnotherCustomer()
            throws Exception {

        ObjectNode request = ticketRequest();

        request.put("customerKey", customerB.getId());

        mockMvc.perform(
                post(TICKETS)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isForbidden());
    }

    @Test
    void ticketCreationUsesServerControlledFields()
            throws Exception {

        ObjectNode request = ticketRequest();

        request.put("customerId", customerB.getId());
        request.put("status", "RESOLVED");
        request.put("assignedAdminId", 999);

        String response = mockMvc.perform(
                post(TICKETS)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long id = objectMapper.readTree(response)
                .get("id").asLong();

        assertEquals(
                customerA.getId(),
                jdbcTemplate.queryForObject(
                        "SELECT customer_id FROM public.support_tickets WHERE id = ?",
                        String.class,
                        id
                )
        );

        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT assigned_admin_id FROM public.support_tickets WHERE id = ?",
                        Long.class,
                        id
                )
        );
    }

    @Test
    void customerCanListOnlyOwnTickets() throws Exception {

        Long ownId = createTicket(tokenA);

        createTicket(tokenB);

        insertHistoricalTicket(customerA);

        mockMvc.perform(
                get(TICKETS)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownId))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCanReadOwnTicket() throws Exception {

        Long id = createTicket(tokenA);

        mockMvc.perform(
                get(TICKETS + "/{id}", id)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void crossCustomerTicketQueryIsRejected()
            throws Exception {

        mockMvc.perform(
                get(TICKETS)
                        .param("customerKey", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());
    }

    @Test
    void customerCannotReadAnotherTicket() throws Exception {

        Long id = createTicket(tokenB);

        mockMvc.perform(
                get(TICKETS + "/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());
    }

    @Test
    void historicalTicketCannotBeAccessed()
            throws Exception {

        Long id = insertHistoricalTicket(customerA);

        mockMvc.perform(
                get(TICKETS + "/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());

        mockMvc.perform(
                get(TICKETS + "/{id}/messages", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());
    }

    @Test
    void customerCanReadOwnTicketMessages()
            throws Exception {

        Long id = createTicket(tokenA);

        mockMvc.perform(
                get(TICKETS + "/{id}/messages", id)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sender").value("CUSTOMER"))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCannotReadAnotherTicketMessages()
            throws Exception {

        Long id = createTicket(tokenB);

        mockMvc.perform(
                get(TICKETS + "/{id}/messages", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isNotFound());
    }

    @Test
    void customerCanSendOwnTicketMessage()
            throws Exception {

        Long id = createTicket(tokenA);

        ObjectNode request = messageRequest("Customer reply");

        request.put("sender", "ADMIN");
        request.put("senderAdminId", 999);
        request.put("customerId", customerB.getId());

        mockMvc.perform(
                post(TICKETS + "/{id}/messages", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sender").value("CUSTOMER"))
                .andExpect(jsonPath("$.message").value("Customer reply"));

        assertEquals(
                2L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*) FROM public.support_messages
                        WHERE ticket_id = ?
                          AND customer_id = ?
                          AND sender = 'CUSTOMER'
                          AND sender_admin_id IS NULL
                        """,
                        Long.class,
                        id,
                        customerA.getId()
                )
        );
    }

    @Test
    void customerCannotSendMessageToAnotherTicket()
            throws Exception {

        Long id = createTicket(tokenB);

        mockMvc.perform(
                post(TICKETS + "/{id}/messages", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageRequest("Unauthorized").toString())
        ).andExpect(status().isNotFound());

        assertEquals(
                1L,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM public.support_messages WHERE ticket_id = ?",
                        Long.class,
                        id
                )
        );
    }

    @Test
    void inactiveTicketsRejectCustomerMessages()
            throws Exception {

        for (String ticketStatus : List.of("RESOLVED", "CLOSED")) {

            Long id = createTicket(tokenA);

            jdbcTemplate.update(
                    """
                    UPDATE public.support_tickets
                    SET status = ?, resolved_at = CURRENT_TIMESTAMP,
                        closed_at = CASE WHEN ? = 'CLOSED'
                            THEN CURRENT_TIMESTAMP ELSE NULL END
                    WHERE id = ?
                    """,
                    ticketStatus,
                    ticketStatus,
                    id
            );

            mockMvc.perform(
                    post(TICKETS + "/{id}/messages", id)
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(messageRequest("New message").toString())
            ).andExpect(status().isConflict());
        }
    }

    @Test
    void customerCanSendChatMessage() throws Exception {

        mockMvc.perform(
                post(CHAT)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageRequest("First chat").toString())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sender").value("CUSTOMER"))
                .andExpect(jsonPath("$.message").value("First chat"));

        assertEquals(
                1L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*) FROM public.support_tickets
                        WHERE customer_id = ? AND status = 'OPEN'
                        """,
                        Long.class,
                        customerA.getId()
                )
        );
    }

    @Test
    void chatReusesExistingActiveTicket() throws Exception {

        Long id = createTicket(tokenA);

        mockMvc.perform(
                post(CHAT)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageRequest("Follow-up chat").toString())
        ).andExpect(status().isOk());

        assertEquals(
                1L,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM public.support_tickets WHERE customer_id = ?",
                        Long.class,
                        customerA.getId()
                )
        );

        assertEquals(
                2L,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM public.support_messages WHERE ticket_id = ?",
                        Long.class,
                        id
                )
        );
    }

    @Test
    void chatReturnsOnlyOwnedMessages() throws Exception {

        createTicket(tokenA);
        createTicket(tokenB);

        Long historicalId = insertHistoricalTicket(customerA);

        insertHistoricalMessage(customerA, historicalId);

        mockMvc.perform(
                get(CHAT)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sender").value("CUSTOMER"))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void crossCustomerChatReadIsRejected()
            throws Exception {

        mockMvc.perform(
                get(CHAT + "/{key}", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());
    }

    @Test
    void crossCustomerChatWriteIsRejected()
            throws Exception {

        ObjectNode request = messageRequest("Unauthorized");

        request.put("customerKey", customerB.getId());

        mockMvc.perform(
                post(CHAT)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request.toString())
        ).andExpect(status().isForbidden());
    }

    @Test
    void invalidSupportRequestsAreRejected()
            throws Exception {

        mockMvc.perform(
                post(TICKETS)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        ).andExpect(status().isBadRequest());

        for (String message : List.of(" ", "x".repeat(5001))) {

            mockMvc.perform(
                    post(CHAT)
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(messageRequest(message).toString())
            ).andExpect(status().isBadRequest());
        }
    }

    @Test
    void customerCannotChangeTicketStatusOrAssignment()
            throws Exception {

        Long id = createTicket(tokenA);

        for (String operation : List.of("status", "assign")) {

            mockMvc.perform(
                    patch(TICKETS + "/{id}/" + operation, id)
                            .header("Authorization", bearer(tokenA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}")
            ).andExpect(status().isForbidden());
        }

        mockMvc.perform(
                delete(TICKETS + "/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());

        assertEquals(
                "OPEN",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM public.support_tickets WHERE id = ?",
                        String.class,
                        id
                )
        );
    }

    @Test
    void customerCanReadOnlyOwnDeliveries()
            throws Exception {

        Long ownId = insertDelivery(customerA, true);

        insertDelivery(customerB, true);
        insertDelivery(customerA, false);

        mockMvc.perform(
                get(DELIVERIES)
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownId))
                .andExpect(jsonPath("$[0].quantity").value(2))
                .andExpect(header().string(
                        "Cache-Control", "no-store"
                ));
    }

    @Test
    void customerCanReadDeliveriesUsingOwnKey()
            throws Exception {

        Long id = insertDelivery(customerA, true);

        mockMvc.perform(
                get(DELIVERIES + "/{key}", customerA.getId())
                        .header("Authorization", bearer(tokenA))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void crossCustomerDeliveryPathIsRejected()
            throws Exception {

        mockMvc.perform(
                get(DELIVERIES + "/{key}", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());
    }

    @Test
    void crossCustomerDeliveryQueryIsRejected()
            throws Exception {

        mockMvc.perform(
                get(DELIVERIES)
                        .param("customerKey", customerB.getId())
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());
    }

    @Test
    void customerCannotModifyDeliverySchedules()
            throws Exception {

        Long id = insertDelivery(customerA, true);

        mockMvc.perform(
                post(DELIVERIES)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        ).andExpect(status().isForbidden());

        mockMvc.perform(
                put(DELIVERIES + "/{id}", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        ).andExpect(status().isForbidden());

        mockMvc.perform(
                patch(DELIVERIES + "/{id}/status", id)
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        ).andExpect(status().isForbidden());

        mockMvc.perform(
                delete(DELIVERIES + "/{id}", id)
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isForbidden());

        assertEquals(
                "SCHEDULED",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM public.delivery_schedules WHERE id = ?",
                        String.class,
                        id
                )
        );
    }

    @Test
    void customerJwtCannotAccessInternalSupport()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/support/tickets")
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isUnauthorized());
    }


    @org.springframework.beans.factory.annotation.Value(
            "${support.service-jwt.secret}")
    private String supportServiceSecret;

    @org.springframework.beans.factory.annotation.Value(
            "${INTERNAL_SERVICE_JWT_SECRET}")
    private String internalServiceSecret;

    private String createServiceToken(
            String encodedSecret,
            String scope) {

        Instant now = Instant.now();

        byte[] secret = java.util.Base64.getDecoder()
                .decode(encodedSecret);

        var key = new javax.crypto.spec.SecretKeySpec(
                secret,
                "HmacSHA256"
        );

        var encoder =
                new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(
                        new com.nimbusds.jose.jwk.source.ImmutableSecret<>(key)
                );

        var claims =
                org.springframework.security.oauth2.jwt.JwtClaimsSet
                        .builder()
                        .issuer("sangam-dairy-admin")
                        .subject("admin-backend")
                        .audience(List.of("sangam-dairy-customer"))
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(300))
                        .claim("scope", scope)
                        .build();

        var header =
                org.springframework.security.oauth2.jwt.JwsHeader
                        .with(
                                org.springframework.security.oauth2.jose.jws
                                        .MacAlgorithm.HS256
                        )
                        .type("JWT")
                        .build();

        return encoder.encode(
                org.springframework.security.oauth2.jwt.JwtEncoderParameters
                        .from(header, claims)
        ).getTokenValue();
    }

    private String validSupportServiceToken() {

        return createServiceToken(
                supportServiceSecret,
                "support:internal"
        );
    }

    private String validInternalServiceToken() {

        return createServiceToken(
                internalServiceSecret,
                "products:read"
        );
    }

    @Test
    void validAdminSupportServiceTokenCanAccessSupport()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/support/summary")
                        .header(
                                "Authorization",
                                bearer(validSupportServiceToken())
                        )
        ).andExpect(status().isOk());
    }

    @Test
    void validInternalServiceTokenCanAccessProducts()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/products")
                        .header(
                                "Authorization",
                                bearer(validInternalServiceToken())
                        )
        ).andExpect(status().isOk());
    }

    @Test
    void internalServiceTokenCannotAccessSupport()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/support/summary")
                        .header(
                                "Authorization",
                                bearer(validInternalServiceToken())
                        )
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void supportServiceTokenCannotAccessInternalProducts()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/products")
                        .header(
                                "Authorization",
                                bearer(validSupportServiceToken())
                        )
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void supportServiceTokenCannotAccessCustomerResources()
            throws Exception {

        String token = validSupportServiceToken();

        for (String path : List.of(TICKETS, CHAT, DELIVERIES)) {

            mockMvc.perform(
                    get(path)
                            .header("Authorization", bearer(token))
            ).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void internalServiceTokenCannotAccessCustomerResources()
            throws Exception {

        String token = validInternalServiceToken();

        for (String path : List.of(TICKETS, CHAT, DELIVERIES)) {

            mockMvc.perform(
                    get(path)
                            .header("Authorization", bearer(token))
            ).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void customerTokenCannotAccessInternalProducts()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/products")
                        .header("Authorization", bearer(tokenA))
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void supportScopeSignedWithInternalSecretIsRejected()
            throws Exception {

        String token = createServiceToken(
                internalServiceSecret,
                "support:internal"
        );

        mockMvc.perform(
                get("/api/internal/support/summary")
                        .header("Authorization", bearer(token))
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void productScopeSignedWithSupportSecretIsRejected()
            throws Exception {

        String token = createServiceToken(
                supportServiceSecret,
                "products:read"
        );

        mockMvc.perform(
                get("/api/internal/products")
                        .header("Authorization", bearer(token))
        ).andExpect(status().isUnauthorized());
    }

    private String executeConcurrentChat(
            String token,
            String message,
            java.util.concurrent.CountDownLatch ready,
            java.util.concurrent.CountDownLatch start)
            throws Exception {

        ready.countDown();

        if (!start.await(
                10,
                java.util.concurrent.TimeUnit.SECONDS)) {

            throw new IllegalStateException(
                    "Concurrent chat start timed out."
            );
        }

        return mockMvc.perform(
                post(CHAT)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageRequest(message).toString())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sender").value("CUSTOMER"))
                .andExpect(jsonPath("$.message").value(message))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    void concurrentChatRequestsReuseOneTicket()
            throws Exception {

        var executor =
                java.util.concurrent.Executors.newFixedThreadPool(2);

        var ready =
                new java.util.concurrent.CountDownLatch(2);

        var start =
                new java.util.concurrent.CountDownLatch(1);

        String firstMessage =
                "Concurrent first " + UUID.randomUUID();

        String secondMessage =
                "Concurrent second " + UUID.randomUUID();

        try {

            var first = executor.submit(
                    () -> executeConcurrentChat(
                            tokenA,
                            firstMessage,
                            ready,
                            start
                    )
            );

            var second = executor.submit(
                    () -> executeConcurrentChat(
                            tokenA,
                            secondMessage,
                            ready,
                            start
                    )
            );

            assertTrue(
                    ready.await(
                            10,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );

            start.countDown();

            assertNotNull(
                    first.get(
                            20,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );

            assertNotNull(
                    second.get(
                            20,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );

            String customerId = customerA.getId();

            assertEquals(
                    1L,
                    jdbcTemplate.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM public.support_tickets
                            WHERE customer_id = ?
                            """,
                            Long.class,
                            customerId
                    )
            );

            Long ticketId = jdbcTemplate.queryForObject(
                    """
                    SELECT id
                    FROM public.support_tickets
                    WHERE customer_id = ?
                      AND status = 'OPEN'
                    """,
                    Long.class,
                    customerId
            );

            assertNotNull(ticketId);

            assertEquals(
                    2L,
                    jdbcTemplate.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM public.support_messages
                            WHERE ticket_id = ?
                            """,
                            Long.class,
                            ticketId
                    )
            );

            assertEquals(
                    2L,
                    jdbcTemplate.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM public.support_messages
                            WHERE ticket_id = ?
                              AND customer_id = ?
                              AND customer_key = ?
                              AND sender = 'CUSTOMER'
                              AND sender_admin_id IS NULL
                              AND message IN (?, ?)
                            """,
                            Long.class,
                            ticketId,
                            customerId,
                            customerId,
                            firstMessage,
                            secondMessage
                    )
            );

            assertEquals(
                    0L,
                    jdbcTemplate.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM public.support_tickets
                            WHERE customer_id = ?
                            """,
                            Long.class,
                            customerB.getId()
                    )
            );

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30,
                            java.util.concurrent.TimeUnit.SECONDS
                    ),
                    "Concurrent chat workers did not terminate."
            );
        }
    }



    private void assertDatabaseConstraintViolation(
            String expectedSqlState,
            Runnable operation) {

        var exception = assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                operation::run
        );

        Throwable cause = exception;

        while (cause != null) {

            if (cause instanceof java.sql.SQLException sqlException) {

                assertEquals(
                        expectedSqlState,
                        sqlException.getSQLState()
                );

                return;
            }

            cause = cause.getCause();
        }

        fail("Expected PostgreSQL constraint violation.");
    }

    private void insertDatabaseMessage(
            Long ticketId,
            String customerId,
            String customerKey,
            String sender,
            Long senderAdminId) {

        jdbcTemplate.update(
                """
                INSERT INTO public.support_messages
                (ticket_id, customer_id, customer_key,
                 message, sender, sender_admin_id, created_at)
                VALUES (?, ?, ?, 'Database integrity test',
                        ?, ?, CURRENT_TIMESTAMP)
                """,
                ticketId,
                customerId,
                customerKey,
                sender,
                senderAdminId
        );
    }

    @Test
    void databaseRejectsMismatchedMessageOwnership()
            throws Exception {

        Long ticketId = createTicket(tokenA);

        assertDatabaseConstraintViolation(
                "23503",
                () -> insertDatabaseMessage(
                        ticketId,
                        customerB.getId(),
                        customerB.getId(),
                        "CUSTOMER",
                        null
                )
        );
    }

    @Test
    void databaseRejectsMismatchedMessageCustomerKey()
            throws Exception {

        Long ticketId = createTicket(tokenA);

        assertDatabaseConstraintViolation(
                "23514",
                () -> insertDatabaseMessage(
                        ticketId,
                        customerA.getId(),
                        customerB.getId(),
                        "CUSTOMER",
                        null
                )
        );
    }

    @Test
    void databaseRejectsCustomerMessageWithAdminId()
            throws Exception {

        Long ticketId = createTicket(tokenA);

        assertDatabaseConstraintViolation(
                "23514",
                () -> insertDatabaseMessage(
                        ticketId,
                        customerA.getId(),
                        customerA.getId(),
                        "CUSTOMER",
                        999L
                )
        );
    }

    @Test
    void databaseRejectsAdminMessageWithoutAdminId()
            throws Exception {

        Long ticketId = createTicket(tokenA);

        assertDatabaseConstraintViolation(
                "23514",
                () -> insertDatabaseMessage(
                        ticketId,
                        customerA.getId(),
                        customerA.getId(),
                        "ADMIN",
                        null
                )
        );
    }

    @Test
    void databaseRejectsAdminMessageWithInvalidAdminId()
            throws Exception {

        Long ticketId = createTicket(tokenA);

        assertDatabaseConstraintViolation(
                "23514",
                () -> insertDatabaseMessage(
                        ticketId,
                        customerA.getId(),
                        customerA.getId(),
                        "ADMIN",
                        0L
                )
        );
    }

    @Test
    void databaseRejectsOrphanSupportMessage() {

        Long missingTicketId = Long.MAX_VALUE;

        assertEquals(
                0L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM public.support_tickets
                        WHERE id = ?
                        """,
                        Long.class,
                        missingTicketId
                )
        );

        assertDatabaseConstraintViolation(
                "23503",
                () -> insertDatabaseMessage(
                        missingTicketId,
                        null,
                        customerA.getId(),
                        "CUSTOMER",
                        null
                )
        );
    }

    @Test
    void databaseRejectsMismatchedTicketCustomerKey()
            throws Exception {

        Long ticketId = createTicket(tokenA);

        assertDatabaseConstraintViolation(
                "23514",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.support_tickets
                        SET customer_key = ?
                        WHERE id = ?
                        """,
                        customerB.getId(),
                        ticketId
                )
        );
    }

    @Test
    void databaseRejectsMismatchedDeliveryOwnership() {

        Long deliveryId = insertDelivery(customerA, true);

        assertDatabaseConstraintViolation(
                "23514",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.delivery_schedules
                        SET customer_key = ?
                        WHERE id = ?
                        """,
                        customerB.getId(),
                        deliveryId
                )
        );
    }

    @Test
    void databaseRejectsInvalidDeliveryQuantity() {

        Long deliveryId = insertDelivery(customerA, true);

        assertDatabaseConstraintViolation(
                "23514",
                () -> jdbcTemplate.update(
                        """
                        UPDATE public.delivery_schedules
                        SET quantity = 0
                        WHERE id = ?
                        """,
                        deliveryId
                )
        );
    }

}
