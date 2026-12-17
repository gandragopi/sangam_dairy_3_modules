package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerAuthOtpChallengeRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerLoginServiceIntegrationTest {

    private static final String PHONE = "9000000097";

    private static final String MOBILE = "+919000000097";

    @Autowired
    private CustomerLoginService loginService;

    @Autowired
    private CustomerAuthOtpTransactionService otpService;

    @Autowired
    private CustomerAccountSecurityService accountSecurityService;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerAuthOtpChallengeRepository challengeRepository;

    @Autowired
    @Qualifier("customerJwtDecoder")
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String customerId;

    private String email;

    private boolean fixtureOwned;

    @BeforeEach
    void setUp() {

        customerId = null;
        fixtureOwned = false;

        email = "login-test-" + UUID.randomUUID()
                + "@example.test";

        assertTrue(
                customerRepository.findByPhone(PHONE).isEmpty()
        );

        assertEquals(
                0L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM public.customer_auth_otp_challenges
                        WHERE destination IN (?, ?)
                        """,
                        Long.class,
                        email,
                        MOBILE
                )
        );

        assertEquals(
                0L,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM public.customer_auth_otp_locks
                        WHERE destination IN (?, ?)
                        """,
                        Long.class,
                        email,
                        MOBILE
                )
        );

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        Customer customer = new Customer();

        customer.setName("OTP Login Test Customer");
        customer.setPhone(PHONE);
        customer.setEmail(email);

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "OtpLoginTestPassword@2026"
                )
        );

        customer.setActive(true);
        customer.setTotalOrders(0);
        customer.setTotalSpent(0.0);

        customer.setEmailVerified(true);
        customer.setEmailVerifiedAt(now);

        customer.setMobileVerified(true);
        customer.setMobileVerifiedAt(now);

        customer.setTokenVersion(0L);
        customer.setPasswordChangedAt(now);

        customerId = customerRepository
                .saveAndFlush(customer)
                .getId();

        fixtureOwned = true;
    }

    @AfterEach
    void cleanUp() {

        if (!fixtureOwned) {
            return;
        }

        jdbcTemplate.update(
                """
                DELETE FROM public.customer_auth_otp_challenges
                WHERE customer_id = ?
                   OR destination IN (?, ?)
                """,
                customerId,
                email,
                MOBILE
        );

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

        jdbcTemplate.update(
                """
                DELETE FROM public.customer_auth_otp_locks
                WHERE destination IN (?, ?)
                """,
                email,
                MOBILE
        );
    }

    private CustomerLoginService.OtpLoginRequest createProof(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination) {

        var prepared = otpService.prepareOtp(
                channel,
                purpose,
                destination
        ).orElseThrow();

        assertTrue(
                otpService.markDelivered(
                        prepared.challengeId(),
                        channel,
                        purpose,
                        destination
                )
        );

        var verified = otpService.verifyOtp(
                prepared.challengeId(),
                channel,
                purpose,
                destination,
                prepared.otp()
        );

        assertTrue(verified.verified());

        assertNotNull(verified.verificationToken());

        return new CustomerLoginService.OtpLoginRequest(
                channel,
                destination,
                prepared.challengeId(),
                verified.verificationToken()
        );
    }

    private CustomerLoginService.OtpLoginRequest mobileProof() {

        return createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                MOBILE
        );
    }

    private CustomerLoginService.OtpLoginRequest emailProof() {

        return createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        );
    }

    private void assertUnauthorized(Runnable action) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        action::run
                );

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode()
        );
    }

    private void assertConsumed(UUID challengeId) {

        assertNotNull(
                challengeRepository.findById(challengeId)
                        .orElseThrow()
                        .getConsumedAt()
        );
    }

    private void assertNotConsumed(UUID challengeId) {

        assertNull(
                challengeRepository.findById(challengeId)
                        .orElseThrow()
                        .getConsumedAt()
        );
    }

    @Test
    void verifiedMobileLoginReturnsValidJwt() {

        var request = mobileProof();

        var result = loginService.loginWithOtp(request);

        assertTrue(result.success());
        assertEquals(customerId, result.customerId());
        assertEquals(PHONE, result.phone());
        assertEquals(email, result.email());
        assertEquals("Bearer", result.tokenType());
        assertEquals(3600L, result.expiresIn());

        Jwt jwt = jwtDecoder.decode(result.token());

        assertEquals(customerId, jwt.getSubject());
        assertEquals(PHONE, jwt.getClaimAsString("phone"));

        assertConsumed(request.challengeId());
    }

    @Test
    void verifiedEmailOtpLoginReturnsValidJwt() {

        var request = emailProof();

        var result = loginService.loginWithOtp(request);

        assertTrue(result.success());
        assertEquals(customerId, result.customerId());
        assertEquals(email, result.email());

        assertEquals(
                customerId,
                jwtDecoder.decode(result.token()).getSubject()
        );

        assertConsumed(request.challengeId());
    }

    @Test
    void mobileLoginDoesNotRequireVerifiedEmail() {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET email_verified = false,
                    email_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        var result = loginService.loginWithOtp(mobileProof());

        assertTrue(result.success());
        assertNull(result.email());
        assertEquals(PHONE, result.phone());

        assertDoesNotThrow(
                () -> jwtDecoder.decode(result.token())
        );
    }

    @Test
    void emailOnlyVerifiedLegacyAccountCanLogin() {

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET mobile_verified = false,
                    mobile_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        var result = loginService.loginWithOtp(emailProof());

        assertTrue(result.success());
        assertEquals(email, result.email());
        assertNull(result.phone());

        Jwt jwt = jwtDecoder.decode(result.token());

        assertNull(jwt.getClaims().get("phone"));
    }

    @Test
    void verificationTokenCannotBeReplayed() {

        var request = mobileProof();

        loginService.loginWithOtp(request);

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertConsumed(request.challengeId());
    }

    @Test
    void incorrectVerificationTokenIsRejected() {

        var valid = mobileProof();

        String token = valid.verificationToken();

        String incorrect =
                (token.startsWith("A") ? "B" : "A")
                        + token.substring(1);

        var invalid = new CustomerLoginService.OtpLoginRequest(
                valid.channel(),
                valid.destination(),
                valid.challengeId(),
                incorrect
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(invalid)
        );

        assertNotConsumed(valid.challengeId());

        assertTrue(
                loginService.loginWithOtp(valid).success()
        );
    }

    @Test
    void malformedVerificationTokenIsRejected() {

        var request = new CustomerLoginService.OtpLoginRequest(
                CustomerOtpChannel.MOBILE,
                MOBILE,
                UUID.randomUUID(),
                "123456"
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );
    }

    @Test
    void nullRequestIsRejected() {

        assertUnauthorized(
                () -> loginService.loginWithOtp(null)
        );
    }

    @Test
    void unknownChallengeIsRejected() {

        var valid = mobileProof();

        var invalid = new CustomerLoginService.OtpLoginRequest(
                valid.channel(),
                valid.destination(),
                UUID.randomUUID(),
                valid.verificationToken()
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(invalid)
        );

        assertNotConsumed(valid.challengeId());
    }

    @Test
    void differentDestinationIsRejected() {

        var valid = mobileProof();

        var invalid = new CustomerLoginService.OtpLoginRequest(
                valid.channel(),
                "+919000000098",
                valid.challengeId(),
                valid.verificationToken()
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(invalid)
        );

        assertNotConsumed(valid.challengeId());
    }

    @Test
    void passwordResetTokenCannotBeUsedForLogin() {

        var request = createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.PASSWORD_RESET,
                MOBILE
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertNotConsumed(request.challengeId());
    }

    @Test
    void emailProofCannotBeUsedForMobileLogin() {

        var valid = emailProof();

        var invalid = new CustomerLoginService.OtpLoginRequest(
                CustomerOtpChannel.MOBILE,
                MOBILE,
                valid.challengeId(),
                valid.verificationToken()
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(invalid)
        );

        assertNotConsumed(valid.challengeId());
    }

    @Test
    void deactivatedCustomerCannotLogin() {

        var request = mobileProof();

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET active = false
                WHERE id = ?
                """,
                customerId
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertNotConsumed(request.challengeId());
    }

    @Test
    void removedMobileVerificationPreventsLogin() {

        var request = mobileProof();

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET mobile_verified = false,
                    mobile_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertNotConsumed(request.challengeId());
    }

    @Test
    void removedEmailVerificationPreventsLogin() {

        var request = emailProof();

        jdbcTemplate.update(
                """
                UPDATE public.customers
                SET email_verified = false,
                    email_verified_at = NULL
                WHERE id = ?
                """,
                customerId
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertNotConsumed(request.challengeId());
    }

    @Test
    void expiredVerificationTokenIsRejected() {

        var request = mobileProof();

        jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at =
                        created_at - INTERVAL '11 minutes',
                    expires_at =
                        expires_at - INTERVAL '11 minutes',
                    resend_available_at =
                        resend_available_at - INTERVAL '11 minutes',
                    delivered_at =
                        delivered_at - INTERVAL '11 minutes',
                    verified_at =
                        verified_at - INTERVAL '11 minutes',
                    verification_token_expires_at =
                        verification_token_expires_at
                        - INTERVAL '11 minutes'
                WHERE challenge_id = ?
                """,
                request.challengeId()
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertNotConsumed(request.challengeId());
    }

    @Test
    void accountInvalidationPreventsPendingOtpLogin() {

        var request = mobileProof();

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status ->
                accountSecurityService.invalidateAuthentication(
                        customerId
                )
        );

        assertUnauthorized(
                () -> loginService.loginWithOtp(request)
        );

        assertNotConsumed(request.challengeId());
    }

    @Test
    void rolledBackLoginRestoresVerificationToken() {

        var request = mobileProof();

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {

            assertTrue(
                    loginService.loginWithOtp(request).success()
            );

            status.setRollbackOnly();
        });

        assertNotConsumed(request.challengeId());

        var result = loginService.loginWithOtp(request);

        assertTrue(result.success());

        assertConsumed(request.challengeId());
    }

    @Test
    void accountInvalidationRevokesOtpLoginJwt() {

        var result = loginService.loginWithOtp(mobileProof());

        assertDoesNotThrow(
                () -> jwtDecoder.decode(result.token())
        );

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status ->
                accountSecurityService.invalidateAuthentication(
                        customerId
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(result.token())
        );
    }

    @Test
    void concurrentLoginConsumesVerificationTokenOnlyOnce()
            throws Exception {

        var request = mobileProof();

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);

        CountDownLatch start = new CountDownLatch(1);

        try {

            java.util.concurrent.Callable<Integer> attempt = () -> {

                ready.countDown();

                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Concurrent login start timed out."
                    );
                }

                TransactionTemplate transaction =
                        new TransactionTemplate(transactionManager);

                transaction.setTimeout(15);

                try {

                    return transaction.execute(status -> {

                        jdbcTemplate.execute(
                                "SET LOCAL lock_timeout = '10s'"
                        );

                        jdbcTemplate.execute(
                                "SET LOCAL statement_timeout = '12s'"
                        );

                        var result =
                                loginService.loginWithOtp(request);

                        assertTrue(result.success());

                        return 200;
                    });

                } catch (ResponseStatusException exception) {

                    return exception.getStatusCode().value();
                }
            };

            Future<Integer> first = executor.submit(attempt);

            Future<Integer> second = executor.submit(attempt);

            assertTrue(ready.await(5, TimeUnit.SECONDS));

            start.countDown();

            List<Integer> statuses = new ArrayList<>();

            statuses.add(first.get(20, TimeUnit.SECONDS));
            statuses.add(second.get(20, TimeUnit.SECONDS));

            Collections.sort(statuses);

            assertEquals(List.of(200, 401), statuses);

            assertConsumed(request.challengeId());

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            20,
                            TimeUnit.SECONDS
                    )
            );
        }
    }

    @Test
    void requestAndResponseDoNotExposeSecretsInToString() {

        var request = mobileProof();

        var result = loginService.loginWithOtp(request);

        assertEquals(
                "OtpLoginRequest[REDACTED]",
                request.toString()
        );

        assertEquals(
                "LoginResult[REDACTED]",
                result.toString()
        );

        assertFalse(
                request.toString()
                        .contains(request.verificationToken())
        );

        assertFalse(
                result.toString().contains(result.token())
        );
    }
}
