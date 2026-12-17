package com.sangam.sangamdairybackend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpDeliveryService;
import com.sangam.sangamdairybackend.service.CustomerPasswordSecurityService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.ArgumentCaptor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "app.cors.allowed-origin-patterns=https://customer.example.com",
    "app.mail.enabled=false",
    "app.sms.enabled=false",
    "app.seed.products.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class AuthControllerIntegrationTest {

    private static final String PHONE = "9000000102";

    private static final String MOBILE = "+91" + PHONE;

    private static final String PASSWORD =
            "OriginalPassword@2026";

    private static final String NEW_PASSWORD =
            "ReplacementPassword@2026";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    @Qualifier("customerJwtDecoder")
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomerAuthOtpDeliveryService deliveryService;

    private String email;

    private static final java.util.concurrent.atomic.AtomicInteger
            CLIENT_SEQUENCE =
            new java.util.concurrent.atomic.AtomicInteger();

    private String testClientAddress;

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            clientPost(String endpoint) {

        return post(endpoint).with(request -> {
            request.setRemoteAddr(testClientAddress);
            return request;
        });
    }

    @BeforeEach
    void setUp() {

        testClientAddress =
                "2001:db8::"
                + Integer.toHexString(
                        CLIENT_SEQUENCE.incrementAndGet()
                );

        email = "auth-api-"
                + UUID.randomUUID()
                + "@example.test";

        assertFalse(customerRepository.existsByPhone(PHONE));
    }

    @AfterEach
    void cleanUp() {

        if (email == null) {
            return;
        }

        jdbcTemplate.update(
                """
                DELETE FROM public.customers
                WHERE phone = ?
                  AND (email = ? OR email IS NULL)
                """,
                PHONE,
                email
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.customer_auth_otp_challenges
                WHERE (channel = 'EMAIL' AND destination = ?)
                   OR (channel = 'MOBILE' AND destination = ?)
                """,
                email,
                MOBILE
        );

        jdbcTemplate.update(
                """
                DELETE FROM public.customer_auth_otp_locks
                WHERE (channel = 'EMAIL' AND destination = ?)
                   OR (channel = 'MOBILE' AND destination = ?)
                """,
                email,
                MOBILE
        );
    }

    private ResultActions postJson(
            String endpoint,
            Map<String, ?> body) throws Exception {

        return mvc.perform(
                clientPost("/api/auth/" + endpoint)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body))
        );
    }

    private JsonNode responseJson(
            ResultActions result) throws Exception {

        return objectMapper.readTree(
                result.andReturn()
                        .getResponse()
                        .getContentAsString()
        );
    }

    private record Proof(
            CustomerOtpChannel channel,
            String destination,
            String challengeId,
            String verificationToken) {
    }

    private Proof createProof(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose) throws Exception {

        String destination =
                channel == CustomerOtpChannel.EMAIL
                        ? email
                        : MOBILE;

        clearInvocations(deliveryService);

        ResultActions requested;

        if (purpose == CustomerOtpPurpose.PASSWORD_RESET) {

            requested = postJson(
                    "forgot-password",
                    Map.of(
                            "channel", channel.name(),
                            "destination", destination
                    )
            );

        } else {

            requested = postJson(
                    "send-otp",
                    Map.of(
                            "channel", channel.name(),
                            "purpose", purpose.name(),
                            "destination", destination
                    )
            );
        }

        JsonNode requestResponse = responseJson(
                requested
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accepted").value(true))
                        .andExpect(jsonPath("$.otp").doesNotExist())
        );

        String challengeId =
                requestResponse.get("challengeId").asText();

        ArgumentCaptor<String> otpCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(deliveryService).deliverOtp(
                eq(channel),
                eq(purpose),
                eq(destination),
                otpCaptor.capture()
        );

        String otp = otpCaptor.getValue();

        assertTrue(otp.matches("[0-9]{6}"));

        JsonNode verificationResponse = responseJson(
                postJson(
                        "verify-otp",
                        Map.of(
                                "channel", channel.name(),
                                "purpose", purpose.name(),
                                "destination", destination,
                                "challengeId", challengeId,
                                "otp", otp
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.otp").doesNotExist())
        );

        String token = verificationResponse
                .get("verificationToken").asText();

        assertTrue(token.matches("[A-Za-z0-9_-]{43}"));

        return new Proof(
                channel,
                destination,
                challengeId,
                token
        );
    }

    private Map<String, Object> registrationBody(
            Proof emailProof,
            Proof mobileProof) {

        Map<String, Object> body = new LinkedHashMap<>();

        body.put(
                "registrationChannel",
                emailProof == null ? "MOBILE" : "EMAIL"
        );

        body.put("name", "Authentication API Test");
        body.put("mobileNumber", PHONE);
        body.put("password", PASSWORD);

        if (emailProof != null) {

            body.put("email", email);
            body.put("emailChallengeId", emailProof.challengeId());

            body.put(
                    "emailVerificationToken",
                    emailProof.verificationToken()
            );
        }

        if (mobileProof != null) {

            body.put("mobileChallengeId", mobileProof.challengeId());

            body.put(
                    "mobileVerificationToken",
                    mobileProof.verificationToken()
            );
        }

        return body;
    }

    private String registerBothContacts() throws Exception {

        Proof emailProof = createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION
        );

        Proof mobileProof = createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION
        );

        JsonNode response = responseJson(
                postJson(
                        "register",
                        registrationBody(emailProof, mobileProof)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.mobileVerified").value(true))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.token").doesNotExist())
        );

        return response.get("customerId").asText();
    }

    private void agePreviousChallenges() {

        jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at = created_at - INTERVAL '61 seconds',
                    expires_at = expires_at - INTERVAL '61 seconds',
                    resend_available_at =
                        resend_available_at - INTERVAL '61 seconds',
                    delivered_at = delivered_at - INTERVAL '61 seconds',
                    verified_at = verified_at - INTERVAL '61 seconds',
                    verification_token_expires_at =
                        verification_token_expires_at - INTERVAL '61 seconds',
                    consumed_at = consumed_at - INTERVAL '61 seconds',
                    invalidated_at = invalidated_at - INTERVAL '61 seconds'
                WHERE (channel = 'EMAIL' AND destination = ?)
                   OR (channel = 'MOBILE' AND destination = ?)
                """,
                email,
                MOBILE
        );
    }

    private String passwordLogin(
            CustomerOtpChannel channel,
            String destination,
            String password) throws Exception {

        JsonNode response = responseJson(
                postJson(
                        "login-password",
                        Map.of(
                                "channel", channel.name(),
                                "destination", destination,
                                "password", password
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.password").doesNotExist())
        );

        return response.get("token").asText();
    }

    private Map<String, String> otpLoginBody(Proof proof) {

        return Map.of(
                "channel", proof.channel().name(),
                "destination", proof.destination(),
                "challengeId", proof.challengeId(),
                "verificationToken", proof.verificationToken()
        );
    }

    @Test
    void emailRegistrationRequiresBothVerifiedContacts()
            throws Exception {

        String customerId = registerBothContacts();

        var customer = customerRepository.findById(customerId)
                .orElseThrow();

        assertTrue(customer.isEmailVerified());
        assertTrue(customer.isMobileVerified());

        assertTrue(
                passwordSecurityService.matches(
                        PASSWORD,
                        customer.getPassword()
                )
        );

        assertNotEquals(PASSWORD, customer.getPassword());
    }

    @Test
    void mobileOnlyRegistrationSucceeds()
            throws Exception {

        Proof mobileProof = createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION
        );

        postJson(
                "register",
                registrationBody(null, mobileProof)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mobileVerified").value(true))
        .andExpect(jsonPath("$.emailVerified").value(false));
    }

    @Test
    void registrationWithoutMobileProofIsRejected()
            throws Exception {

        Proof emailProof = createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION
        );

        Map<String, Object> body =
                registrationBody(emailProof, null);

        postJson("register", body)
                .andExpect(status().isUnauthorized());

        assertFalse(customerRepository.existsByPhone(PHONE));
    }

    @Test
    void legacyRegistrationWithoutVerificationIsRejected()
            throws Exception {

        postJson(
                "register",
                Map.of(
                        "name", "Legacy Test",
                        "email", email,
                        "phone", PHONE,
                        "password", PASSWORD
                )
        )
        .andExpect(status().isBadRequest());

        assertFalse(customerRepository.existsByPhone(PHONE));
    }

    @Test
    void emailAndMobilePasswordLoginIssueValidJwt()
            throws Exception {

        String customerId = registerBothContacts();

        String emailJwt = passwordLogin(
                CustomerOtpChannel.EMAIL,
                email,
                PASSWORD
        );

        String mobileJwt = passwordLogin(
                CustomerOtpChannel.MOBILE,
                MOBILE,
                PASSWORD
        );

        assertEquals(
                customerId,
                jwtDecoder.decode(emailJwt).getSubject()
        );

        assertEquals(
                customerId,
                jwtDecoder.decode(mobileJwt).getSubject()
        );
    }

    @Test
    void legacyPasswordLoginRemainsCompatible()
            throws Exception {

        String customerId = registerBothContacts();

        JsonNode response = responseJson(
                postJson(
                        "login-password",
                        Map.of(
                                "phone", PHONE,
                                "password", PASSWORD
                        )
                )
                .andExpect(status().isOk())
        );

        assertEquals(
                customerId,
                jwtDecoder.decode(
                        response.get("token").asText()
                ).getSubject()
        );
    }

    @Test
    void wrongPasswordReturnsGenericUnauthorized()
            throws Exception {

        registerBothContacts();

        postJson(
                "login-password",
                Map.of(
                        "channel", "EMAIL",
                        "destination", email,
                        "password", "IncorrectPassword@2026"
                )
        )
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value(
                "Invalid or expired credentials."
        ))
        .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void emailOtpLoginIssuesJwtAndRejectsReplay()
            throws Exception {

        String customerId = registerBothContacts();

        agePreviousChallenges();

        Proof proof = createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN
        );

        JsonNode response = responseJson(
                postJson("login-otp", otpLoginBody(proof))
                        .andExpect(status().isOk())
        );

        assertEquals(
                customerId,
                jwtDecoder.decode(
                        response.get("token").asText()
                ).getSubject()
        );

        postJson("login-otp", otpLoginBody(proof))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mobileOtpLoginIssuesValidJwt()
            throws Exception {

        String customerId = registerBothContacts();

        agePreviousChallenges();

        Proof proof = createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        JsonNode response = responseJson(
                postJson("login-otp", otpLoginBody(proof))
                        .andExpect(status().isOk())
        );

        assertEquals(
                customerId,
                jwtDecoder.decode(
                        response.get("token").asText()
                ).getSubject()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"EMAIL", "MOBILE"})
    void passwordRecoveryRevokesJwtAndRejectsReplay(
            String channelName) throws Exception {

        String customerId = registerBothContacts();

        String oldJwt = passwordLogin(
                CustomerOtpChannel.EMAIL,
                email,
                PASSWORD
        );

        agePreviousChallenges();

        Proof proof = createProof(
                CustomerOtpChannel.valueOf(channelName),
                CustomerOtpPurpose.PASSWORD_RESET
        );

        Map<String, String> resetBody = Map.of(
                "channel", proof.channel().name(),
                "destination", proof.destination(),
                "challengeId", proof.challengeId(),
                "verificationToken", proof.verificationToken(),
                "newPassword", NEW_PASSWORD,
                "confirmPassword", NEW_PASSWORD
        );

        postJson("reset-password", resetBody)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(oldJwt)
        );

        postJson("reset-password", resetBody)
                .andExpect(status().isUnauthorized());

        String newJwt = passwordLogin(
                CustomerOtpChannel.EMAIL,
                email,
                NEW_PASSWORD
        );

        assertEquals(
                customerId,
                jwtDecoder.decode(newJwt).getSubject()
        );
    }

    @Test
    void unknownAccountRecoveryReturnsGenericAcceptance()
            throws Exception {

        postJson(
                "forgot-password",
                Map.of(
                        "channel", "EMAIL",
                        "destination", email
                )
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accepted").value(true))
        .andExpect(jsonPath("$.otp").doesNotExist());

        verify(deliveryService, never()).deliverOtp(
                any(),
                any(),
                anyString(),
                anyString()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "send-otp",
            "verify-otp",
            "register",
            "login-password",
            "login-otp",
            "forgot-password",
            "reset-password"
    })
    void rejectsGetRequestsToAuthenticationEndpoints(
            String endpoint) throws Exception {

        mvc.perform(get("/api/auth/" + endpoint))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsUnknownAuthenticationRoute()
            throws Exception {

        postJson("unknown-auth-route", Map.of())
                .andExpect(status().isForbidden());
    }

    @Test
    void approvedOriginAllowsAuthenticationPreflight()
            throws Exception {

        mvc.perform(options("/api/auth/login-password")
                .header(
                        HttpHeaders.ORIGIN,
                        "https://customer.example.com"
                )
                .header(
                        HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                        "POST"
                )
                .header(
                        HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                        "Content-Type"
                ))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://customer.example.com"
                ));
    }

    @Test
    void unapprovedOriginCannotAccessAuthenticationApi()
            throws Exception {

        mvc.perform(clientPost("/api/auth/login-password")
                .header(
                        HttpHeaders.ORIGIN,
                        "https://unapproved.example.com"
                )
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void malformedAuthenticationRequestIsNotCached()
            throws Exception {

        mvc.perform(clientPost("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.success").value(false));
    }
}
