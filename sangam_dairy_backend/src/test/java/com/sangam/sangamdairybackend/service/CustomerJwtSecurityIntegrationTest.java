package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.spec.SecretKeySpec;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerJwtSecurityIntegrationTest {

    private static final String PHONE = "9000000095";

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerJwtService jwtService;

    @Autowired
    private CustomerAccountSecurityService accountSecurityService;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    @Qualifier("customerJwtDecoder")
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Value("${customer.service-jwt.secret}")
    private String encodedSecret;

    private Customer customer;

    private String customerId;

    private String email;

    @BeforeEach
    void setUp() {

        customerId = null;

        email = "jwt-test-" + UUID.randomUUID()
                + "@example.test";

        assertTrue(
                customerRepository.findByPhone(PHONE).isEmpty(),
                "JWT test mobile number must be unused."
        );

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer fixture = new Customer();

        fixture.setName("JWT Test Customer");
        fixture.setPhone(PHONE);
        fixture.setEmail(email);

        fixture.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "JwtTestPassword@2026"
                )
        );

        fixture.setActive(true);
        fixture.setTotalOrders(0);
        fixture.setTotalSpent(0.0);

        fixture.setMobileVerified(true);
        fixture.setMobileVerifiedAt(now);

        fixture.setEmailVerified(true);
        fixture.setEmailVerifiedAt(now);

        fixture.setTokenVersion(0L);
        fixture.setPasswordChangedAt(now);

        customer = customerRepository.saveAndFlush(fixture);

        customerId = customer.getId();
    }

    @AfterEach
    void cleanUp() {

        if (customerId != null) {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customers
                    WHERE id = ?
                      AND phone = ?
                      AND email = ?
                    """,
                    customerId,
                    PHONE,
                    email
            );
        }
    }

    private String validToken() {

        return jwtService.generateToken(customer);
    }

    private Map<String, Object> validClaims() {

        Instant now = Instant.now();

        Map<String, Object> claims = new HashMap<>();

        claims.put("iss", "sangam-dairy-customer");
        claims.put("sub", customerId);
        claims.put(
                "aud",
                List.of("sangam-dairy-customer-api")
        );

        claims.put("iat", now);
        claims.put("exp", now.plusSeconds(3600));
        claims.put("jti", UUID.randomUUID().toString());

        claims.put("customerId", customerId);
        claims.put("scope", "customer");
        claims.put("phone", PHONE);
        claims.put("tokenVersion", 0L);

        return claims;
    }

    private String sign(
            Map<String, Object> claims,
            byte[] secret) {

        SecretKeySpec key = new SecretKeySpec(
                secret,
                "HmacSHA256"
        );

        JwtEncoder encoder = new NimbusJwtEncoder(
                new ImmutableSecret<>(key)
        );

        JwtClaimsSet claimSet = JwtClaimsSet.builder()
                .claims(values -> values.putAll(claims))
                .build();

        JwsHeader header =
                JwsHeader.with(MacAlgorithm.HS256)
                        .type("JWT")
                        .build();

        return encoder.encode(
                JwtEncoderParameters.from(
                        header,
                        claimSet
                )
        ).getTokenValue();
    }

    private String sign(Map<String, Object> claims) {

        return sign(
                claims,
                Base64.getDecoder().decode(encodedSecret)
        );
    }

    private void assertRejected(String token) {

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    private void assertRejectedClaim(
            String name,
            Object value) {

        Map<String, Object> claims = validClaims();

        claims.put(name, value);

        assertRejected(sign(claims));
    }

    private void assertMissingClaimRejected(String name) {

        Map<String, Object> claims = validClaims();

        claims.remove(name);

        assertRejected(sign(claims));
    }

    @Test
    void validTokenIsAccepted() {

        Jwt decoded = jwtDecoder.decode(validToken());

        assertEquals(customerId, decoded.getSubject());

        assertEquals(
                customerId,
                decoded.getClaimAsString("customerId")
        );

        assertEquals(
                PHONE,
                decoded.getClaimAsString("phone")
        );

        assertEquals(
                0L,
                ((Number) decoded.getClaims()
                        .get("tokenVersion")).longValue()
        );

        assertEquals(
                "customer",
                decoded.getClaimAsString("scope")
        );

        assertNotNull(decoded.getId());
    }

    @Test
    void tokenLifetimeIsExactlyOneHour() {

        Jwt decoded = jwtDecoder.decode(validToken());

        assertEquals(
                3600,
                java.time.Duration.between(
                        decoded.getIssuedAt(),
                        decoded.getExpiresAt()
                ).getSeconds()
        );
    }

    @Test
    void independentlyIssuedTokensHaveDifferentIdentifiers() {

        Jwt first = jwtDecoder.decode(validToken());

        Jwt second = jwtDecoder.decode(validToken());

        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void missingTokenVersionIsRejected() {

        assertMissingClaimRejected("tokenVersion");
    }

    @Test
    void negativeTokenVersionIsRejected() {

        assertRejectedClaim("tokenVersion", -1L);
    }

    @Test
    void stringTokenVersionIsRejected() {

        assertRejectedClaim("tokenVersion", "0");
    }

    @Test
    void fractionalTokenVersionIsRejected() {

        assertRejectedClaim("tokenVersion", 0.5);
    }

    @Test
    void incorrectTokenVersionIsRejected() {

        assertRejectedClaim("tokenVersion", 1L);
    }

    @Test
    void missingJwtIdentifierIsRejected() {

        assertMissingClaimRejected("jti");
    }

    @Test
    void malformedJwtIdentifierIsRejected() {

        assertRejectedClaim("jti", "invalid-id");
    }

    @Test
    void incorrectIssuerIsRejected() {

        assertRejectedClaim("iss", "incorrect-issuer");
    }

    @Test
    void incorrectAudienceIsRejected() {

        assertRejectedClaim(
                "aud",
                List.of("incorrect-audience")
        );
    }

    @Test
    void additionalAudienceIsRejected() {

        assertRejectedClaim(
                "aud",
                List.of(
                        "sangam-dairy-customer-api",
                        "unexpected-audience"
                )
        );
    }

    @Test
    void incorrectScopeIsRejected() {

        assertRejectedClaim("scope", "admin");
    }

    @Test
    void additionalScopeIsRejected() {

        assertRejectedClaim("scope", "customer admin");
    }

    @Test
    void mismatchedCustomerIdIsRejected() {

        assertRejectedClaim(
                "customerId",
                "OTHER-CUSTOMER"
        );
    }

    @Test
    void missingCustomerIdIsRejected() {

        assertMissingClaimRejected("customerId");
    }

    @Test
    void incorrectPhoneClaimIsRejected() {

        assertRejectedClaim("phone", "9000000096");
    }

    @Test
    void missingVerifiedPhoneClaimIsRejected() {

        assertMissingClaimRejected("phone");
    }

    @Test
    void expiredTokenIsRejected() {

        Map<String, Object> claims = validClaims();

        Instant now = Instant.now();

        claims.put("iat", now.minusSeconds(3601));
        claims.put("exp", now.minusSeconds(1));

        assertRejected(sign(claims));
    }

    @Test
    void futureIssuedTokenIsRejected() {

        Map<String, Object> claims = validClaims();

        Instant issuedAt = Instant.now()
                .plusSeconds(120);

        claims.put("iat", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(3600));

        assertRejected(sign(claims));
    }

    @Test
    void excessiveTokenLifetimeIsRejected() {

        Map<String, Object> claims = validClaims();

        Instant issuedAt = Instant.now();

        claims.put("iat", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(3601));

        assertRejected(sign(claims));
    }

    @Test
    void missingIssuedAtIsRejected() {

        assertMissingClaimRejected("iat");
    }

    @Test
    void missingExpirationIsRejected() {

        assertMissingClaimRejected("exp");
    }

    @Test
    void expirationBeforeIssuedAtIsRejected()
            throws Exception {

        Instant now = Instant.now();

        com.nimbusds.jwt.JWTClaimsSet claims =
                new com.nimbusds.jwt.JWTClaimsSet.Builder()
                        .issuer("sangam-dairy-customer")
                        .subject(customerId)
                        .audience("sangam-dairy-customer-api")
                        .issueTime(
                                java.util.Date.from(
                                        now.minusSeconds(5)
                                )
                        )
                        .expirationTime(
                                java.util.Date.from(
                                        now.minusSeconds(10)
                                )
                        )
                        .jwtID(UUID.randomUUID().toString())
                        .claim("customerId", customerId)
                        .claim("scope", "customer")
                        .claim("phone", PHONE)
                        .claim("tokenVersion", 0L)
                        .build();

        com.nimbusds.jwt.SignedJWT signedJwt =
                new com.nimbusds.jwt.SignedJWT(
                        new com.nimbusds.jose.JWSHeader.Builder(
                                com.nimbusds.jose.JWSAlgorithm.HS256
                        )
                                .type(
                                        com.nimbusds.jose.JOSEObjectType.JWT
                                )
                                .build(),
                        claims
                );

        signedJwt.sign(
                new com.nimbusds.jose.crypto.MACSigner(
                        Base64.getDecoder().decode(encodedSecret)
                )
        );

        String token = signedJwt.serialize();

        assertNotNull(token);

        assertRejected(token);
    }

    @Test
    void incorrectSignatureIsRejected() {

        byte[] differentSecret =
                Base64.getDecoder().decode(encodedSecret);

        differentSecret[0] ^= 1;

        assertRejected(
                sign(validClaims(), differentSecret)
        );
    }

    @Test
    void inactiveCustomerTokenIsRejected() {

        String token = validToken();

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET active = false
                WHERE id = ?
                """,
                customerId
        );

        assertRejected(token);
    }

    @Test
    void deletedCustomerTokenIsRejected() {

        String token = validToken();

        jdbcTemplate.update(
                "DELETE FROM public.customers WHERE id = ?",
                customerId
        );

        assertRejected(token);
    }

    @Test
    void completelyUnverifiedCustomerTokenIsRejected() {

        String token = validToken();

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET mobile_verified = false,
                    mobile_verified_at = NULL,
                    email_verified = false,
                    email_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        assertRejected(token);
    }

    @Test
    void removedMobileVerificationInvalidatesPhoneClaim() {

        String token = validToken();

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET mobile_verified = false,
                    mobile_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        assertRejected(token);
    }

    @Test
    void emailVerifiedAccountCanReceiveTokenWithoutPhoneClaim() {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET mobile_verified = false,
                    mobile_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        Customer refreshed = customerRepository
                .findById(customerId)
                .orElseThrow();

        Jwt decoded = jwtDecoder.decode(
                jwtService.generateToken(refreshed)
        );

        assertNull(decoded.getClaims().get("phone"));
    }

    @Test
    void accountInvalidationRevokesPreviouslyIssuedToken() {

        String oldToken = validToken();

        assertDoesNotThrow(
                () -> jwtDecoder.decode(oldToken)
        );

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status ->
                accountSecurityService.invalidateAuthentication(
                        customerId
                )
        );

        assertRejected(oldToken);

        Customer refreshed = customerRepository
                .findById(customerId)
                .orElseThrow();

        assertEquals(1L, refreshed.getTokenVersion());

        String newToken =
                jwtService.generateToken(refreshed);

        assertDoesNotThrow(
                () -> jwtDecoder.decode(newToken)
        );
    }

    @Test
    void passwordChangeRevokesPreviouslyIssuedToken() {

        String oldToken = validToken();

        String encodedPassword =
                passwordSecurityService.encodeNewPassword(
                        "NewJwtTestPassword@2026"
                );

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status ->
                accountSecurityService.recordPasswordChange(
                        customerId,
                        encodedPassword
                )
        );

        assertRejected(oldToken);

        Customer refreshed = customerRepository
                .findById(customerId)
                .orElseThrow();

        assertEquals(1L, refreshed.getTokenVersion());

        assertTrue(
                passwordSecurityService.matches(
                        "NewJwtTestPassword@2026",
                        refreshed.getPassword()
                )
        );

        assertDoesNotThrow(
                () -> jwtDecoder.decode(
                        jwtService.generateToken(refreshed)
                )
        );
    }

    @Test
    void rolledBackAccountInvalidationPreservesToken() {

        String token = validToken();

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {

            accountSecurityService.invalidateAuthentication(
                    customerId
            );

            status.setRollbackOnly();
        });

        assertDoesNotThrow(
                () -> jwtDecoder.decode(token)
        );

        Customer refreshed = customerRepository
                .findById(customerId)
                .orElseThrow();

        assertEquals(0L, refreshed.getTokenVersion());
    }

    @Test
    void tokenGenerationRejectsInactiveCustomer() {

        customer.setActive(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> jwtService.generateToken(customer)
        );
    }

    @Test
    void tokenGenerationRejectsUnverifiedCustomer() {

        customer.setMobileVerified(false);
        customer.setMobileVerifiedAt(null);

        customer.setEmailVerified(false);
        customer.setEmailVerifiedAt(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> jwtService.generateToken(customer)
        );
    }
}
