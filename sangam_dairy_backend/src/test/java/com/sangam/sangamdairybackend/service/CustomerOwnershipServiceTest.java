package com.sangam.sangamdairybackend.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class CustomerOwnershipServiceTest {

    private static final String CUSTOMER_ID =
            "CUST-TEST-001";

    private static final String OTHER_CUSTOMER_ID =
            "CUST-TEST-002";

    private static final String PHONE =
            "9000000101";

    private final CustomerOwnershipService service =
            new CustomerOwnershipService();

    private Jwt createJwt(
            Consumer<Jwt.Builder> customizer) {

        Instant now = Instant.now();

        Jwt.Builder builder = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(CUSTOMER_ID)
                .issuer("sangam-dairy-customer")
                .audience(List.of(
                        "sangam-dairy-customer-api"
                ))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .claim("customerId", CUSTOMER_ID)
                .claim("scope", "customer")
                .claim("phone", PHONE);

        customizer.accept(builder);

        return builder.build();
    }

    private Jwt validJwt() {
        return createJwt(builder -> {});
    }

    private void assertStatus(
            HttpStatus expected,
            Runnable action) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        action::run
                );

        assertEquals(
                expected,
                exception.getStatusCode()
        );
    }

    @Test
    void shouldReturnAuthenticatedCustomerId() {

        assertEquals(
                CUSTOMER_ID,
                service.requireCustomerId(validJwt())
        );
    }

    @Test
    void shouldRejectMissingAuthentication() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(null)
        );
    }

    @Test
    void shouldRejectMissingSubject() {

        Jwt jwt = createJwt(builder ->
                builder.claims(claims ->
                        claims.remove("sub")
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectBlankSubject() {

        Jwt jwt = createJwt(builder ->
                builder.subject(" ")
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectOversizedCustomerId() {

        String oversizedId = "A".repeat(256);

        Jwt jwt = createJwt(builder ->
                builder.subject(oversizedId)
                        .claim("customerId", oversizedId)
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectMissingCustomerIdClaim() {

        Jwt jwt = createJwt(builder ->
                builder.claims(claims ->
                        claims.remove("customerId")
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectMismatchedCustomerIdClaim() {

        Jwt jwt = createJwt(builder ->
                builder.claim(
                        "customerId",
                        OTHER_CUSTOMER_ID
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectMissingScope() {

        Jwt jwt = createJwt(builder ->
                builder.claims(claims ->
                        claims.remove("scope")
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectIncorrectScope() {

        Jwt jwt = createJwt(builder ->
                builder.claim("scope", "products:read")
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectMissingIssuer() {

        Jwt jwt = createJwt(builder ->
                builder.claims(claims ->
                        claims.remove("iss")
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectIncorrectIssuer() {

        Jwt jwt = createJwt(builder ->
                builder.issuer("sangam-dairy-admin")
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectMissingAudience() {

        Jwt jwt = createJwt(builder ->
                builder.claims(claims ->
                        claims.remove("aud")
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectIncorrectAudience() {

        Jwt jwt = createJwt(builder ->
                builder.audience(
                        List.of("another-api")
                )
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldRejectAdditionalAudience() {

        Jwt jwt = createJwt(builder ->
                builder.audience(List.of(
                        "sangam-dairy-customer-api",
                        "another-api"
                ))
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireCustomerId(jwt)
        );
    }

    @Test
    void shouldResolveMissingCustomerKeyFromJwt() {

        assertEquals(
                CUSTOMER_ID,
                service.resolveCustomerKey(
                        validJwt(),
                        null
                )
        );
    }

    @Test
    void shouldAcceptMatchingCustomerKey() {

        assertEquals(
                CUSTOMER_ID,
                service.resolveCustomerKey(
                        validJwt(),
                        CUSTOMER_ID
                )
        );
    }

    @Test
    void shouldRejectAnotherCustomerKey() {

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.resolveCustomerKey(
                        validJwt(),
                        OTHER_CUSTOMER_ID
                )
        );
    }

    @Test
    void shouldRejectBlankCustomerKey() {

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.resolveCustomerKey(
                        validJwt(),
                        " "
                )
        );
    }

    @Test
    void shouldRejectModifiedCustomerKey() {

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.resolveCustomerKey(
                        validJwt(),
                        CUSTOMER_ID + " "
                )
        );
    }

    @Test
    void shouldRejectCustomerKeyWithoutAuthentication() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.resolveCustomerKey(
                        null,
                        CUSTOMER_ID
                )
        );
    }

    @Test
    void shouldAllowOwnedResource() {

        assertDoesNotThrow(
                () -> service.requireResourceOwnership(
                        validJwt(),
                        CUSTOMER_ID
                )
        );
    }

    @Test
    void shouldRejectAnotherCustomerResource() {

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> service.requireResourceOwnership(
                        validJwt(),
                        OTHER_CUSTOMER_ID
                )
        );
    }

    @Test
    void shouldRejectResourceWithoutOwner() {

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> service.requireResourceOwnership(
                        validJwt(),
                        null
                )
        );
    }

    @Test
    void shouldRejectResourceWithoutAuthentication() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireResourceOwnership(
                        null,
                        CUSTOMER_ID
                )
        );
    }

    @Test
    void shouldReturnVerifiedMobileClaim() {

        assertEquals(
                PHONE,
                service.requireVerifiedMobile(validJwt())
        );
    }

    @Test
    void shouldRejectMissingMobileClaim() {

        Jwt jwt = createJwt(builder ->
                builder.claims(claims ->
                        claims.remove("phone")
                )
        );

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.requireVerifiedMobile(jwt)
        );
    }

    @Test
    void shouldRejectBlankMobileClaim() {

        Jwt jwt = createJwt(builder ->
                builder.claim("phone", " ")
        );

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.requireVerifiedMobile(jwt)
        );
    }

    @Test
    void shouldRejectNonStringMobileClaim() {

        Jwt jwt = createJwt(builder ->
                builder.claim("phone", 1234567890L)
        );

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> service.requireVerifiedMobile(jwt)
        );
    }

    @Test
    void shouldRejectMobileAccessWithoutAuthentication() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.requireVerifiedMobile(null)
        );
    }
}