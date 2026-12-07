package com.sangam.sangamdairybackend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.SupportTicket;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.SupportMessageRepository;
import com.sangam.sangamdairybackend.repository.SupportTicketAuditRepository;
import com.sangam.sangamdairybackend.repository.SupportTicketRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/sangam_dairy_support_test",
        "spring.datasource.username=sangam_dairy_support_test_user",
        "spring.datasource.password=${SUPPORT_TEST_DB_PASSWORD}",
        "spring.flyway.enabled=true",
        "spring.flyway.clean-disabled=true",
        "spring.flyway.baseline-on-migrate=false",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false",
        "spring.mail.test-connection=false"
})
@org.springframework.test.context.ContextConfiguration(initializers = TestDatabaseSafetyInitializer.class)
@AutoConfigureMockMvc
class SupportManagementIntegrationTests {

    private static final String BASE_URL = "/api/internal/support";
    private static final Instant INITIAL_TIMESTAMP =
            Instant.parse("2026-01-01T00:00:00.123456789Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private SupportTicketRepository ticketRepository;

    @Autowired
    private SupportMessageRepository messageRepository;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private SupportTicketAuditRepository auditRepository;

    @Autowired
    private com.sangam.sangamdairybackend.service.SupportManagementService supportService;

    @Value("${support.service-jwt.secret}")
    private String encodedSecret;

    @Value("${support.service-jwt.issuer}")
    private String issuer;

    @Value("${support.service-jwt.audience}")
    private String audience;

    @Value("${support.service-jwt.subject}")
    private String subject;

    @Value("${support.service-jwt.scope}")
    private String scope;

    private String customerKey;
    private Long ticketId;
    private String token;
    private boolean databaseVerified;

    @BeforeEach
    void setUp() throws Exception {

        assertThat(jdbcTemplate.queryForObject(
                "SELECT current_database()", String.class))
                .isEqualTo("sangam_dairy_support_test");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT current_user", String.class))
                .isEqualTo("sangam_dairy_support_test_user");

        databaseVerified = true;

        token = createToken(scope);

        String uniqueId = UUID.randomUUID()
                .toString()
                .replace("-", "");

        Customer customer = new Customer();
        customer.setId("TEST-" + uniqueId.substring(0, 12));
        customer.setName("Support Regression Customer");
        customer.setEmail(uniqueId + "@example.invalid");
        customer.setPhone("TEST-" + uniqueId.substring(0, 10));
        customer.setCity("Test City");
        customer.setActive(true);

        Customer savedCustomer =
                customerRepository.saveAndFlush(customer);

        customerKey = savedCustomer.getId();

        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey(customerKey);
        ticket.setCategory("Delivery");
        ticket.setSubject("Support regression test");
        ticket.setDescription("Synthetic automated test ticket");
        ticket.setStatus("OPEN");
        ticket.setCreatedAt(INITIAL_TIMESTAMP);
        ticket.setUpdatedAt(INITIAL_TIMESTAMP);

        ticketId = ticketRepository.saveAndFlush(ticket).getId();
    }

    @AfterEach
    void cleanUp() {

        if (!databaseVerified) {
            return;
        }

        if (ticketId != null) {

            messageRepository.deleteAll(
                    messageRepository
                            .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)
            );

            auditRepository.deleteAll(
                    auditRepository
                            .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)
            );

            ticketRepository.deleteById(ticketId);
        }

        if (customerKey != null) {
            customerRepository.deleteById(customerKey);
        }
    }

    @Test
    void adminReplyReturns201AndPersistsExactlyOneMessage()
            throws Exception {

        String response = mockMvc.perform(
                        post(BASE_URL + "/tickets/{id}/messages", ticketId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "adminId": 1,
                                            "message": "Regression test reply"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketId").value(ticketId))
                .andExpect(jsonPath("$.sender").value("ADMIN"))
                .andExpect(jsonPath("$.senderAdminId").value(1))
                .andExpect(jsonPath("$.message")
                        .value("Regression test reply"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode body = objectMapper.readTree(response);

        var messages = messageRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId);

        assertThat(messages).hasSize(1);

        var savedMessage = messages.getFirst();

        assertThat(savedMessage.getId())
                .isEqualTo(body.get("id").asLong());

        assertThat(savedMessage.getCustomerKey())
                .isEqualTo(customerKey);

        assertThat(savedMessage.getCreatedAt())
                .isEqualTo(readInstant(body, "createdAt"));

        assertMicrosecondPrecision(savedMessage.getCreatedAt());
    }

    @Test
    void invalidStatusTransitionReturns409WithoutMutation()
            throws Exception {

        SupportTicket before =
                ticketRepository.findById(ticketId).orElseThrow();

        mockMvc.perform(
                        patch(BASE_URL + "/tickets/{id}/status", ticketId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "status": "CLOSED",
                                            "updatedByAdminId": 1
                                        }
                                        """))
                .andExpect(status().isConflict());

        SupportTicket after =
                ticketRepository.findById(ticketId).orElseThrow();

        assertThat(after.getStatus()).isEqualTo("OPEN");

        assertThat(after.getUpdatedAt())
                .isEqualTo(before.getUpdatedAt());

        assertThat(after.getClosedAt()).isNull();

        assertThat(auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId))
                .isEmpty();
    }

    @Test
    void invalidStatusValueReturns400WithoutMutation()
            throws Exception {

        mockMvc.perform(
                        patch(BASE_URL + "/tickets/{id}/status", ticketId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "status": "INVALID",
                                            "updatedByAdminId": 1
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        assertThat(ticketRepository.findById(ticketId)
                .orElseThrow().getStatus())
                .isEqualTo("OPEN");

        assertThat(auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId))
                .isEmpty();
    }

    @Test
    void statusUpdatesReturnPersistedTimestampsAndAuditRecords()
            throws Exception {

        Instant initialUpdatedAt = ticketRepository
                .findById(ticketId)
                .orElseThrow()
                .getUpdatedAt();

        JsonNode inProgress = changeStatus("IN_PROGRESS");

        assertThat(readInstant(inProgress, "updatedAt"))
                .isAfter(initialUpdatedAt);

        assertTicketTimestamps(inProgress);

        JsonNode resolved = changeStatus("RESOLVED");

        assertThat(resolved.get("resolvedAt").isNull()).isFalse();

        assertTicketTimestamps(resolved);

        JsonNode reopened = changeStatus("IN_PROGRESS");

        assertThat(reopened.get("resolvedAt").isNull()).isTrue();

        assertTicketTimestamps(reopened);

        JsonNode resolvedAgain = changeStatus("RESOLVED");

        assertTicketTimestamps(resolvedAgain);

        JsonNode closed = changeStatus("CLOSED");

        assertThat(closed.get("closedAt").isNull()).isFalse();

        assertTicketTimestamps(closed);

        var audits = auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId);

        assertThat(audits).hasSize(5);

        assertThat(audits)
                .extracting(audit -> audit.getAction())
                .containsOnly("STATUS_CHANGED");

        assertThat(audits)
                .extracting(audit -> audit.getOldValue())
                .containsExactly(
                        "OPEN",
                        "IN_PROGRESS",
                        "RESOLVED",
                        "IN_PROGRESS",
                        "RESOLVED"
                );

        assertThat(audits)
                .extracting(audit -> audit.getNewValue())
                .containsExactly(
                        "IN_PROGRESS",
                        "RESOLVED",
                        "IN_PROGRESS",
                        "RESOLVED",
                        "CLOSED"
                );

        audits.forEach(audit -> {
            assertThat(audit.getActorAdminId()).isEqualTo(1L);
            assertMicrosecondPrecision(audit.getCreatedAt());
        });
    }

    @Test
    void assignmentReturnsPersistedTimestampAndAuditRecord()
            throws Exception {

        Instant before = ticketRepository.findById(ticketId)
                .orElseThrow().getUpdatedAt();

        String response = mockMvc.perform(
                        patch(BASE_URL + "/tickets/{id}/assign", ticketId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "assignedAdminId": 10,
                                            "assignedByAdminId": 1
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAdminId").value(10))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode body = objectMapper.readTree(response);

        assertThat(readInstant(body, "updatedAt")).isAfter(before);

        assertTicketTimestamps(body);

        assertThat(ticketRepository.findById(ticketId)
                .orElseThrow().getAssignedAdminId())
                .isEqualTo(10L);

        var audits = auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId);

        assertThat(audits).hasSize(1);

        var audit = audits.getFirst();

        assertThat(audit.getAction()).isEqualTo("ASSIGNED");
        assertThat(audit.getActorAdminId()).isEqualTo(1L);
        assertThat(audit.getNewValue()).isEqualTo("10");

        assertMicrosecondPrecision(audit.getCreatedAt());
    }

    @Test
    void missingServiceJwtReturns401() throws Exception {

        mockMvc.perform(
                        get(BASE_URL + "/tickets/{id}", ticketId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidServiceJwtReturns401() throws Exception {

        mockMvc.perform(
                        get(BASE_URL + "/tickets/{id}", ticketId)
                                .header("Authorization",
                                        "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void incorrectServiceScopeReturns401() throws Exception {

        String invalidScopeToken = createToken("incorrect:scope");

        mockMvc.perform(
                        get(BASE_URL + "/tickets/{id}", ticketId)
                                .header("Authorization",
                                        "Bearer " + invalidScopeToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void legacyPublicTicketEndpointRemainsBlocked()
            throws Exception {

        mockMvc.perform(get("/api/support/tickets"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ticketCreationPreservesMicrosecondPrecision() {

        SupportTicket saved = ticketRepository
                .findById(ticketId)
                .orElseThrow();

        Instant expected =
                Instant.parse("2026-01-01T00:00:00.123456Z");

        assertThat(saved.getCreatedAt()).isEqualTo(expected);
        assertThat(saved.getUpdatedAt()).isEqualTo(expected);

        assertThat(saved.getResolvedAt()).isNull();
        assertThat(saved.getClosedAt()).isNull();
    }

    private JsonNode changeStatus(String newStatus)
            throws Exception {

        String request = objectMapper.createObjectNode()
                .put("status", newStatus)
                .put("updatedByAdminId", 1)
                .toString();

        String response = mockMvc.perform(
                        patch(BASE_URL + "/tickets/{id}/status", ticketId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(newStatus))
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response);
    }

    private void assertTicketTimestamps(JsonNode body)
            throws Exception {

        SupportTicket saved = ticketRepository
                .findById(ticketId)
                .orElseThrow();

        assertThat(readInstant(body, "createdAt"))
                .isEqualTo(saved.getCreatedAt());

        assertThat(readInstant(body, "updatedAt"))
                .isEqualTo(saved.getUpdatedAt());

        assertThat(readInstant(body, "resolvedAt"))
                .isEqualTo(saved.getResolvedAt());

        assertThat(readInstant(body, "closedAt"))
                .isEqualTo(saved.getClosedAt());

        assertMicrosecondPrecision(saved.getCreatedAt());
        assertMicrosecondPrecision(saved.getUpdatedAt());
        assertMicrosecondPrecision(saved.getResolvedAt());
        assertMicrosecondPrecision(saved.getClosedAt());

        String getResponse = mockMvc.perform(
                        get(BASE_URL + "/tickets/{id}", ticketId)
                                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode retrieved = objectMapper.readTree(getResponse);

        assertThat(retrieved.get("createdAt"))
                .isEqualTo(body.get("createdAt"));

        assertThat(retrieved.get("updatedAt"))
                .isEqualTo(body.get("updatedAt"));

        assertThat(retrieved.get("resolvedAt"))
                .isEqualTo(body.get("resolvedAt"));

        assertThat(retrieved.get("closedAt"))
                .isEqualTo(body.get("closedAt"));
    }

    private Instant readInstant(JsonNode body, String field) {

        JsonNode value = body.get(field);

        assertThat(value)
                .as("Timestamp field: " + field)
                .isNotNull();

        return value.isNull()
                ? null
                : Instant.parse(value.asText());
    }

    private void assertMicrosecondPrecision(Instant timestamp) {

        if (timestamp != null) {
            assertThat(timestamp.getNano() % 1000).isZero();
        }
    }

    private String createToken(String tokenScope)
            throws Exception {

        Instant now = Instant.now();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject(subject)
                .claim("scope", tokenScope)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(120)))
                .jwtID(UUID.randomUUID().toString())
                .build();

        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims
        );

        jwt.sign(new MACSigner(
                Base64.getDecoder().decode(encodedSecret)
        ));

        return jwt.serialize();
    }

    @Test
    void reassignmentPreservesAuditHistory() throws Exception {
        assign(10);
        JsonNode body = assign(20);
        assertTicketTimestamps(body);
        assertThat(ticketRepository.findById(ticketId).orElseThrow()
                .getAssignedAdminId()).isEqualTo(20L);
        var audits = auditRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId);
        assertThat(audits).hasSize(2);
        assertThat(audits.getFirst().getOldValue()).isNull();
        assertThat(audits.getFirst().getNewValue()).isEqualTo("10");
        assertThat(audits.getLast().getOldValue()).isEqualTo("10");
        assertThat(audits.getLast().getNewValue()).isEqualTo("20");
        assertThat(audits).allSatisfy(a -> {
            assertThat(a.getAction()).isEqualTo("ASSIGNED");
            assertThat(a.getActorAdminId()).isEqualTo(1L);
        });
    }

    private JsonNode assign(long adminId) throws Exception {
        return objectMapper.readTree(mockMvc.perform(
                patch(BASE_URL + "/tickets/{id}/assign", ticketId)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.createObjectNode()
                        .put("assignedAdminId", adminId)
                        .put("assignedByAdminId", 1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedAdminId").value(adminId))
                .andReturn().getResponse().getContentAsString());
    }

    @Test
    void closedTicketRejectsWritesWithoutMutation() throws Exception {
        assign(10);
        changeStatus("IN_PROGRESS");
        changeStatus("RESOLVED");
        JsonNode closed = changeStatus("CLOSED");
        mockMvc.perform(post(BASE_URL + "/tickets/{id}/messages", ticketId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"adminId\":1,\"message\":\"Rejected reply\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch(BASE_URL + "/tickets/{id}/assign", ticketId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assignedAdminId\":20,\"assignedByAdminId\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch(BASE_URL + "/tickets/{id}/status", ticketId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_PROGRESS\",\"updatedByAdminId\":1}"))
                .andExpect(status().isConflict());
        var saved = ticketRepository.findById(ticketId).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo("CLOSED");
        assertThat(saved.getAssignedAdminId()).isEqualTo(10L);
        assertTicketTimestamps(closed);
        assertThat(messageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)).isEmpty();
        assertThat(auditRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)).hasSize(4);
    }

    @Test
    void statusAndAssignmentRollBackWhenAuditSaveFails() {
        var before = ticketRepository.findById(ticketId).orElseThrow();
        org.mockito.Mockito.doThrow(new IllegalStateException("Injected audit failure"))
                .when(auditRepository).save(org.mockito.ArgumentMatchers.any(
                        com.sangam.sangamdairybackend.entity.SupportTicketAudit.class));
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> supportService.updateStatus(
                    ticketId, new com.sangam.sangamdairybackend.dto.SupportStatusRequest("IN_PROGRESS", 1L)))
                    .isInstanceOf(IllegalStateException.class).hasMessage("Injected audit failure");
            var afterStatus = ticketRepository.findById(ticketId).orElseThrow();
            assertThat(afterStatus.getStatus()).isEqualTo(before.getStatus());
            assertThat(afterStatus.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> supportService.assignTicket(
                    ticketId, new com.sangam.sangamdairybackend.dto.SupportAssignmentRequest(10L, 1L)))
                    .isInstanceOf(IllegalStateException.class).hasMessage("Injected audit failure");
            var afterAssignment = ticketRepository.findById(ticketId).orElseThrow();
            assertThat(afterAssignment.getAssignedAdminId()).isEqualTo(before.getAssignedAdminId());
            assertThat(afterAssignment.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
            assertThat(auditRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)).isEmpty();
        } finally {
            org.mockito.Mockito.reset(auditRepository);
        }
    }

    @Test
    void rejectsInvalidSignedJwtClaimsAndSignature() throws Exception {
        Instant now = Instant.now();
        byte[] key = Base64.getDecoder().decode(encodedSecret);
        byte[] wrongKey = key.clone();
        wrongKey[0] ^= 1;
        rejectToken(signToken(issuer, audience, subject, now, now.plusSeconds(120), wrongKey));
        rejectToken(signToken("wrong-issuer", audience, subject, now, now.plusSeconds(120), key));
        rejectToken(signToken(issuer, "wrong-audience", subject, now, now.plusSeconds(120), key));
        rejectToken(signToken(issuer, audience, "wrong-subject", now, now.plusSeconds(120), key));
        rejectToken(signToken(issuer, audience, subject, now.minusSeconds(240), now.minusSeconds(120), key));
        rejectToken(signToken(issuer, audience, subject, now, now.plusSeconds(301), key));
        rejectToken(signToken(issuer, audience, subject, now.plusSeconds(120), now.plusSeconds(240), key));
    }

    private String signToken(String iss, String aud, String sub, Instant iat,
                             Instant exp, byte[] key) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(JOSEObjectType.JWT).build(), new JWTClaimsSet.Builder()
                .issuer(iss).audience(aud).subject(sub).claim("scope", scope)
                .issueTime(Date.from(iat)).expirationTime(Date.from(exp))
                .jwtID(UUID.randomUUID().toString()).build());
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
    }

    private void rejectToken(String jwt) throws Exception {
        mockMvc.perform(get(BASE_URL + "/tickets/{id}", ticketId)
                .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dateFiltersUseUtcMidnightBoundaries() throws Exception {
        var ticket = ticketRepository.findById(ticketId).orElseThrow();
        for (String instant : new String[]{"2026-01-01T00:00:00Z", "2026-01-01T23:59:59.999999Z",
                "2025-12-31T23:59:59.999999Z", "2026-01-02T00:00:00Z"}) {
            ticket.setCreatedAt(Instant.parse(instant));
            ticket = ticketRepository.saveAndFlush(ticket);
            int expected = instant.startsWith("2026-01-01") ? 1 : 0;
            mockMvc.perform(get(BASE_URL + "/tickets")
                    .header("Authorization", "Bearer " + token)
                    .param("ticketId", ticketId.toString())
                    .param("fromDate", "2026-01-01").param("toDate", "2026-01-01"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(expected))
                    .andExpect(jsonPath("$.content.length()").value(expected));
        }
    }

    @Test
    void paginationAndDateRangeValidation() throws Exception {
        for (String path : new String[]{BASE_URL + "/tickets", BASE_URL + "/tickets/" + ticketId + "/messages",
                BASE_URL + "/customers/" + customerKey + "/tickets"}) {
            for (String[] params : new String[][]{{"page", "-1"}, {"size", "0"}, {"size", "101"}}) {
                mockMvc.perform(get(path).header("Authorization", "Bearer " + token)
                        .param(params[0], params[1])).andExpect(status().isBadRequest());
            }
        }
        mockMvc.perform(get(BASE_URL + "/tickets").header("Authorization", "Bearer " + token)
                .param("fromDate", "2026-01-02").param("toDate", "2026-01-01"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE_URL + "/tickets").header("Authorization", "Bearer " + token)
                .param("ticketId", ticketId.toString()).param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(0));
    }
}
