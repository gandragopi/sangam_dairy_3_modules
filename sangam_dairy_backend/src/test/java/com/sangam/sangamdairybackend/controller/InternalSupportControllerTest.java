package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.SupportServiceSecurityConfig;
import com.sangam.sangamdairybackend.dto.SupportAssignmentRequest;
import com.sangam.sangamdairybackend.dto.SupportReplyRequest;
import com.sangam.sangamdairybackend.dto.SupportStatusRequest;
import com.sangam.sangamdairybackend.service.SupportManagementService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalSupportController.class)
@Import(SupportServiceSecurityConfig.class)
@TestPropertySource(properties = {
    "support.service-jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "support.service-jwt.issuer=test-support-issuer",
    "support.service-jwt.audience=test-support-audience",
    "support.service-jwt.subject=test-support-service",
    "support.service-jwt.scope=support:manage",
    "support.service-jwt.max-lifetime-seconds=300"
})
class InternalSupportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupportManagementService supportManagementService;

    @Test
    void rejectsRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void getsTicketsWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets")
                .param("page", "0")
                .param("size", "20")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTickets(
            isNull(), isNull(), isNull(), isNull(),
            isNull(), isNull(), eq(0), eq(20)
        );
    }

    @Test
    void getsTicketDetailsWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets/101")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTicket(101L);
    }

    @Test
    void getsTicketMessagesWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/tickets/101/messages")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getMessages(101L);
    }

    @Test
    void submitsAdminReplyWithValidRequest() throws Exception {
        mockMvc.perform(post("/api/internal/support/tickets/101/messages")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "adminId": 10,
                      "message": "We are checking your issue."
                    }
                    """))
            .andExpect(status().isCreated());

        verify(supportManagementService)
            .reply(eq(101L), any(SupportReplyRequest.class));
    }

    @Test
    void rejectsAdminReplyWithInvalidRequest() throws Exception {
        mockMvc.perform(post("/api/internal/support/tickets/101/messages")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "adminId": 0,
                      "message": " "
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(supportManagementService, never())
            .reply(anyLong(), any(SupportReplyRequest.class));
    }

    @Test
    void updatesTicketStatusWithValidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/status")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "status": "IN_PROGRESS",
                      "updatedByAdminId": 10
                    }
                    """))
            .andExpect(status().isOk());

        verify(supportManagementService)
            .updateStatus(eq(101L), any(SupportStatusRequest.class));
    }

    @Test
    void rejectsStatusUpdateWithInvalidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/status")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "status": " ",
                      "updatedByAdminId": 0
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(supportManagementService, never())
            .updateStatus(anyLong(), any(SupportStatusRequest.class));
    }

    @Test
    void assignsTicketWithValidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/assign")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "assignedAdminId": 20,
                      "assignedByAdminId": 10
                    }
                    """))
            .andExpect(status().isOk());

        verify(supportManagementService)
            .assignTicket(eq(101L), any(SupportAssignmentRequest.class));
    }

    @Test
    void rejectsAssignmentWithInvalidRequest() throws Exception {
        mockMvc.perform(patch("/api/internal/support/tickets/101/assign")
                .with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "assignedAdminId": 0,
                      "assignedByAdminId": 10
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(supportManagementService, never())
            .assignTicket(anyLong(), any(SupportAssignmentRequest.class));
    }

    @Test
    void getsSupportSummaryWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/summary")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getSummary();
    }

    @Test
    void getsCustomerTicketHistoryWithAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/support/customers/CUST-101/tickets")
                .param("page", "0")
                .param("size", "20")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService)
            .getCustomerTickets("CUST-101", 0, 20);
    }

    @Test
    void acceptsAdminDateOnlyFilters() throws Exception {

        mockMvc.perform(get("/api/internal/support/tickets")
                .param("fromDate", "2026-12-16")
                .param("toDate", "2026-12-16")
                .param("page", "0")
                .param("size", "20")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTickets(
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq(java.time.LocalDate.of(2026, 12, 16)),
                eq(java.time.LocalDate.of(2026, 12, 16)),
                eq(0),
                eq(20)
        );
    }

    @Test
    void rejectsInvalidDateFilter() throws Exception {

        mockMvc.perform(get("/api/internal/support/tickets")
                .param("fromDate", "invalid-date")
                .with(jwt()))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(supportManagementService);
    }

    @Test
    void rejectsInvalidCalendarDate() throws Exception {

        mockMvc.perform(get("/api/internal/support/tickets")
                .param("toDate", "2026-02-30")
                .with(jwt()))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(supportManagementService);
    }

    @Test
    void acceptsDateFilterWithoutEndDate() throws Exception {

        mockMvc.perform(get("/api/internal/support/tickets")
                .param("fromDate", "2026-12-16")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTickets(
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq(java.time.LocalDate.of(2026, 12, 16)),
                isNull(),
                eq(0),
                eq(20)
        );
    }

    @Test
    void acceptsDateFilterWithoutStartDate() throws Exception {

        mockMvc.perform(get("/api/internal/support/tickets")
                .param("toDate", "2026-12-16")
                .with(jwt()))
            .andExpect(status().isOk());

        verify(supportManagementService).getTickets(
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq(java.time.LocalDate.of(2026, 12, 16)),
                eq(0),
                eq(20)
        );
    }



    @org.springframework.beans.factory.annotation.Value(
            "${support.service-jwt.secret}")
    private String supportSigningSecret;

    private java.util.Map<String, Object> validSupportClaims() {

        java.time.Instant now = java.time.Instant.now();

        java.util.Map<String, Object> claims =
                new java.util.HashMap<>();

        claims.put("iss", "test-support-issuer");
        claims.put("sub", "test-support-service");
        claims.put(
                "aud",
                java.util.List.of("test-support-audience")
        );

        claims.put("scope", "support:manage");
        claims.put("iat", now);
        claims.put("exp", now.plusSeconds(300));

        return claims;
    }

    private String signSupportToken(
            java.util.Map<String, Object> claims,
            byte[] secret) {

        var key = new javax.crypto.spec.SecretKeySpec(
                secret,
                "HmacSHA256"
        );

        var encoder =
                new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(
                        new com.nimbusds.jose.jwk.source.ImmutableSecret<>(key)
                );

        var claimSet =
                org.springframework.security.oauth2.jwt.JwtClaimsSet
                        .builder()
                        .claims(values -> values.putAll(claims))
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
                        .from(header, claimSet)
        ).getTokenValue();
    }

    private String signSupportToken(
            java.util.Map<String, Object> claims) {

        return signSupportToken(
                claims,
                java.util.Base64.getDecoder()
                        .decode(supportSigningSecret)
        );
    }

    private void assertSupportTokenRejected(String token)
            throws Exception {

        mockMvc.perform(
                get("/api/internal/support/summary")
                        .header("Authorization", "Bearer " + token)
        ).andExpect(status().isUnauthorized());

        verifyNoInteractions(supportManagementService);
    }

    private void assertInvalidSupportClaim(
            String name,
            Object value) throws Exception {

        var claims = validSupportClaims();

        claims.put(name, value);

        assertSupportTokenRejected(signSupportToken(claims));
    }

    private void assertMissingSupportClaim(String name)
            throws Exception {

        var claims = validSupportClaims();

        claims.remove(name);

        assertSupportTokenRejected(signSupportToken(claims));
    }

    @Test
    void validSignedSupportTokenIsAccepted() throws Exception {

        String token = signSupportToken(validSupportClaims());

        mockMvc.perform(
                get("/api/internal/support/summary")
                        .header("Authorization", "Bearer " + token)
        ).andExpect(status().isOk());

        verify(supportManagementService).getSummary();
    }

    @Test
    void invalidSupportTokenSignatureIsRejected()
            throws Exception {

        byte[] wrongSecret = java.util.Base64.getDecoder()
                .decode(supportSigningSecret);

        wrongSecret[0] ^= 1;

        assertSupportTokenRejected(
                signSupportToken(validSupportClaims(), wrongSecret)
        );
    }

    @Test
    void malformedSupportTokenIsRejected() throws Exception {

        assertSupportTokenRejected("invalid.jwt.token");
    }

    @Test
    void incorrectSupportIssuerIsRejected() throws Exception {

        assertInvalidSupportClaim("iss", "incorrect-issuer");
    }

    @Test
    void incorrectSupportAudienceIsRejected() throws Exception {

        assertInvalidSupportClaim(
                "aud",
                java.util.List.of("incorrect-audience")
        );
    }

    @Test
    void incorrectSupportSubjectIsRejected() throws Exception {

        assertInvalidSupportClaim("sub", "incorrect-service");
    }

    @Test
    void incorrectSupportScopeIsRejected() throws Exception {

        assertInvalidSupportClaim("scope", "products:read");
    }

    @Test
    void additionalSupportScopeIsRejected() throws Exception {

        assertInvalidSupportClaim(
                "scope",
                "support:manage products:write"
        );
    }

    @Test
    void missingSupportScopeIsRejected() throws Exception {

        assertMissingSupportClaim("scope");
    }

    @Test
    void missingSupportIssuedAtIsRejected() throws Exception {

        assertMissingSupportClaim("iat");
    }

    @Test
    void missingSupportExpirationIsRejected() throws Exception {

        assertMissingSupportClaim("exp");
    }

    @Test
    void expiredSupportTokenIsRejected() throws Exception {

        var claims = validSupportClaims();

        java.time.Instant now = java.time.Instant.now();

        claims.put("iat", now.minusSeconds(420));
        claims.put("exp", now.minusSeconds(120));

        assertSupportTokenRejected(signSupportToken(claims));
    }

    @Test
    void futureIssuedSupportTokenIsRejected() throws Exception {

        var claims = validSupportClaims();

        java.time.Instant issuedAt =
                java.time.Instant.now().plusSeconds(120);

        claims.put("iat", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(300));

        assertSupportTokenRejected(signSupportToken(claims));
    }

    @Test
    void excessiveSupportTokenLifetimeIsRejected()
            throws Exception {

        var claims = validSupportClaims();

        java.time.Instant issuedAt = java.time.Instant.now();

        claims.put("iat", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(301));

        assertSupportTokenRejected(signSupportToken(claims));
    }

}
