package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerAuthOtpChallengeRepository;
import com.sangam.sangamdairybackend.repository.CustomerPasswordLoginAttemptRepository;
import com.sangam.sangamdairybackend.service.CustomerPasswordResetService.PasswordResetRequest;
import com.sangam.sangamdairybackend.service.CustomerPasswordAuthenticationService.PasswordLoginRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerPasswordResetServiceIntegrationTest {

    private static final String PHONE = "9000000101";

    private static final String MOBILE = "+91" + PHONE;

    private static final String OLD_PASSWORD =
            "OriginalPassword@2026";

    private static final String NEW_PASSWORD =
            "ReplacementPassword@2026";

    @Autowired
    private CustomerPasswordResetService resetService;

    @Autowired
    private CustomerAuthOtpTransactionService otpService;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    private CustomerPasswordAuthenticationService authenticationService;

    @Autowired
    private CustomerPasswordLoginRateLimitService rateLimitService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerAuthOtpChallengeRepository challengeRepository;

    @Autowired
    private CustomerPasswordLoginAttemptRepository attemptRepository;

    @Autowired
    private CustomerJwtService jwtService;

    @Autowired
    @Qualifier("customerJwtDecoder")
    private JwtDecoder jwtDecoder;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    private String customerId;

    private String email;

    @BeforeEach
    void setUp() {

        transactionTemplate =
                new TransactionTemplate(transactionManager);

        transactionTemplate.setTimeout(20);

        email = "password-reset-"
                + UUID.randomUUID()
                + "@example.test";

        assertFalse(customerRepository.existsByPhone(PHONE));

        customerId = transactionTemplate.execute(status -> {

            Customer customer = new Customer();

            customer.setName("Password Reset Test");
            customer.setEmail(email);
            customer.setPhone(PHONE);
            customer.setActive(true);

            customer.setPassword(
                    passwordSecurityService.encodeNewPassword(
                            OLD_PASSWORD
                    )
            );

            customer.setEmailVerified(true);
            customer.setEmailVerifiedAt(Instant.now());

            customer.setMobileVerified(true);
            customer.setMobileVerifiedAt(Instant.now());

            customer.setTokenVersion(0L);

            return customerRepository
                    .saveAndFlush(customer)
                    .getId();
        });

        assertNotNull(customerId);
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
    }

    private record Proof(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose,
            String destination,
            UUID challengeId,
            String token) {
    }

    private Proof createProof(
            CustomerOtpChannel channel,
            CustomerOtpPurpose purpose) {

        String destination =
                channel == CustomerOtpChannel.EMAIL
                        ? email
                        : MOBILE;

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

        return new Proof(
                channel,
                purpose,
                destination,
                prepared.challengeId(),
                verified.verificationToken()
        );
    }

    private Proof emailProof() {

        return createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET
        );
    }

    private PasswordResetRequest request(
            Proof proof,
            String password,
            String confirmation) {

        return new PasswordResetRequest(
                proof.channel(),
                proof.destination(),
                proof.challengeId(),
                proof.token(),
                password,
                confirmation
        );
    }

    private Customer account() {

        return customerRepository.findById(customerId)
                .orElseThrow();
    }

    private void assertStatus(
            HttpStatus expected,
            Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(expected, exception.getStatusCode());
    }

    private void assertTokenNotConsumed(Proof proof) {

        assertNull(
                challengeRepository.findById(
                        proof.challengeId()
                ).orElseThrow().getConsumedAt()
        );
    }

    @Test
    void emailPasswordResetUpdatesPasswordAndVersion() {

        Proof proof = emailProof();

        assertTrue(
                resetService.resetPassword(
                        request(proof, NEW_PASSWORD, NEW_PASSWORD)
                ).success()
        );

        Customer customer = account();

        assertTrue(
                passwordSecurityService.matches(
                        NEW_PASSWORD,
                        customer.getPassword()
                )
        );

        assertFalse(
                passwordSecurityService.matches(
                        OLD_PASSWORD,
                        customer.getPassword()
                )
        );

        assertEquals(1L, customer.getTokenVersion());
        assertNotNull(customer.getPasswordChangedAt());

        assertNotNull(
                challengeRepository.findById(
                        proof.challengeId()
                ).orElseThrow().getConsumedAt()
        );
    }

    @Test
    void mobilePasswordResetSucceeds() {

        Proof proof = createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.PASSWORD_RESET
        );

        assertTrue(
                resetService.resetPassword(
                        request(proof, NEW_PASSWORD, NEW_PASSWORD)
                ).success()
        );

        assertTrue(
                passwordSecurityService.matches(
                        NEW_PASSWORD,
                        account().getPassword()
                )
        );
    }

    @Test
    void passwordConfirmationMismatchDoesNotConsumeToken() {

        Proof proof = emailProof();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> resetService.resetPassword(
                        request(
                                proof,
                                NEW_PASSWORD,
                                OLD_PASSWORD
                        )
                )
        );

        assertTokenNotConsumed(proof);
        assertEquals(0L, account().getTokenVersion());
    }

    @Test
    void weakPasswordDoesNotConsumeToken() {

        Proof proof = emailProof();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> resetService.resetPassword(
                        request(proof, "short", "short")
                )
        );

        assertTokenNotConsumed(proof);
    }

    @Test
    void incorrectVerificationTokenIsRejected() {

        Proof proof = emailProof();

        String wrongToken =
                (proof.token().charAt(0) == 'A' ? "B" : "A")
                        + proof.token().substring(1);

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> resetService.resetPassword(
                        new PasswordResetRequest(
                                proof.channel(),
                                proof.destination(),
                                proof.challengeId(),
                                wrongToken,
                                NEW_PASSWORD,
                                NEW_PASSWORD
                        )
                )
        );

        assertTokenNotConsumed(proof);
    }

    @Test
    void consumedResetTokenCannotBeReplayed() {

        Proof proof = emailProof();

        PasswordResetRequest request =
                request(proof, NEW_PASSWORD, NEW_PASSWORD);

        assertTrue(resetService.resetPassword(request).success());

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> resetService.resetPassword(request)
        );

        assertEquals(1L, account().getTokenVersion());
    }

    @Test
    void loginVerificationTokenCannotResetPassword() {

        Proof proof = createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> resetService.resetPassword(
                        request(proof, NEW_PASSWORD, NEW_PASSWORD)
                )
        );

        assertTokenNotConsumed(proof);
    }

    @Test
    void tokenCannotBeUsedThroughDifferentChannel() {

        Proof proof = emailProof();

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> resetService.resetPassword(
                        new PasswordResetRequest(
                                CustomerOtpChannel.MOBILE,
                                MOBILE,
                                proof.challengeId(),
                                proof.token(),
                                NEW_PASSWORD,
                                NEW_PASSWORD
                        )
                )
        );

        assertTokenNotConsumed(proof);
    }

    @Test
    void expiredResetTokenIsRejected() {

        Proof proof = emailProof();

        jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at = created_at - INTERVAL '20 minutes',
                    expires_at = expires_at - INTERVAL '20 minutes',
                    resend_available_at = resend_available_at - INTERVAL '20 minutes',
                    delivered_at = delivered_at - INTERVAL '20 minutes',
                    verified_at = verified_at - INTERVAL '20 minutes',
                    verification_token_expires_at =
                        verification_token_expires_at - INTERVAL '20 minutes'
                WHERE challenge_id = ?
                """,
                proof.challengeId()
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> resetService.resetPassword(
                        request(proof, NEW_PASSWORD, NEW_PASSWORD)
                )
        );

        assertTokenNotConsumed(proof);
    }

    @Test
    void passwordResetRevokesExistingJwt() {

        String oldJwt = jwtService.generateToken(account());

        assertEquals(
                customerId,
                jwtDecoder.decode(oldJwt).getSubject()
        );

        Proof proof = emailProof();

        resetService.resetPassword(
                request(proof, NEW_PASSWORD, NEW_PASSWORD)
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(oldJwt)
        );

        String newJwt = jwtService.generateToken(account());

        assertEquals(
                1L,
                ((Number) jwtDecoder.decode(newJwt)
                        .getClaim("tokenVersion")).longValue()
        );
    }

    @Test
    void passwordResetClearsExistingPasswordLockout() {

        transactionTemplate.executeWithoutResult(status -> {

            for (int i = 0; i < 5; i++) {
                rateLimitService.recordFailure(customerId);
            }
        });

        assertEquals(
                5,
                attemptRepository.findById(customerId)
                        .orElseThrow().getFailedAttempts()
        );

        Proof proof = emailProof();

        resetService.resetPassword(
                request(proof, NEW_PASSWORD, NEW_PASSWORD)
        );

        var attempt = attemptRepository.findById(customerId)
                .orElseThrow();

        assertEquals(0, attempt.getFailedAttempts());
        assertNull(attempt.getLockedUntil());

        assertTrue(
                authenticationService.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                email,
                                NEW_PASSWORD
                        )
                ).success()
        );
    }

    @Test
    void oldPasswordCannotAuthenticateAfterReset() {

        Proof proof = emailProof();

        resetService.resetPassword(
                request(proof, NEW_PASSWORD, NEW_PASSWORD)
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> authenticationService.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                email,
                                OLD_PASSWORD
                        )
                )
        );

        assertTrue(
                authenticationService.loginWithPassword(
                        new PasswordLoginRequest(
                                CustomerOtpChannel.EMAIL,
                                email,
                                NEW_PASSWORD
                        )
                ).success()
        );
    }

    @Test
    void passwordResetInvalidatesOutstandingLoginChallenge() {

        Proof loginProof = createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN
        );

        jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at = created_at - INTERVAL '61 seconds',
                    expires_at = expires_at - INTERVAL '61 seconds',
                    resend_available_at = resend_available_at - INTERVAL '61 seconds',
                    delivered_at = delivered_at - INTERVAL '61 seconds',
                    verified_at = verified_at - INTERVAL '61 seconds',
                    verification_token_expires_at =
                        verification_token_expires_at - INTERVAL '61 seconds'
                WHERE challenge_id = ?
                """,
                loginProof.challengeId()
        );

        Proof resetProof = emailProof();

        resetService.resetPassword(
                request(resetProof, NEW_PASSWORD, NEW_PASSWORD)
        );

        assertNotNull(
                challengeRepository.findById(
                        loginProof.challengeId()
                ).orElseThrow().getInvalidatedAt()
        );
    }

    @Test
    void inactiveAccountCannotResetPassword() {

        Proof proof = emailProof();

        transactionTemplate.executeWithoutResult(status -> {

            Customer customer =
                    customerRepository.findCustomerByIdForUpdate(
                            customerId
                    ).orElseThrow();

            customer.setActive(false);

            customerRepository.saveAndFlush(customer);
        });

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> resetService.resetPassword(
                        request(proof, NEW_PASSWORD, NEW_PASSWORD)
                )
        );

        assertTokenNotConsumed(proof);
    }

    @Test
    void transactionRollbackRestoresPasswordAndResetToken() {

        Proof proof = emailProof();

        transactionTemplate.executeWithoutResult(status -> {

            assertTrue(
                    resetService.resetPassword(
                            request(proof, NEW_PASSWORD, NEW_PASSWORD)
                    ).success()
            );

            status.setRollbackOnly();
        });

        assertEquals(0L, account().getTokenVersion());

        assertTrue(
                passwordSecurityService.matches(
                        OLD_PASSWORD,
                        account().getPassword()
                )
        );

        assertTokenNotConsumed(proof);

        assertTrue(
                resetService.resetPassword(
                        request(proof, NEW_PASSWORD, NEW_PASSWORD)
                ).success()
        );
    }

    @Test
    void concurrentResetRequestsConsumeTokenOnlyOnce()
            throws Exception {

        Proof proof = emailProof();

        PasswordResetRequest request =
                request(proof, NEW_PASSWORD, NEW_PASSWORD);

        var executor = Executors.newFixedThreadPool(2);

        CountDownLatch start = new CountDownLatch(1);

        java.util.concurrent.Callable<Boolean> operation = () -> {

            assertTrue(start.await(10, TimeUnit.SECONDS));

            try {

                return resetService.resetPassword(request)
                        .success();

            } catch (ResponseStatusException exception) {

                assertEquals(
                        HttpStatus.UNAUTHORIZED,
                        exception.getStatusCode()
                );

                return false;
            }
        };

        try {

            var first = executor.submit(operation);
            var second = executor.submit(operation);

            start.countDown();

            boolean firstResult =
                    first.get(30, TimeUnit.SECONDS);

            boolean secondResult =
                    second.get(30, TimeUnit.SECONDS);

            assertNotEquals(firstResult, secondResult);

            assertEquals(1L, account().getTokenVersion());

        } finally {

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30,
                            TimeUnit.SECONDS
                    )
            );
        }
    }

    @Test
    void passwordResetRequestDoesNotExposeSensitiveValues() {

        Proof proof = emailProof();

        PasswordResetRequest request =
                request(proof, NEW_PASSWORD, NEW_PASSWORD);

        assertEquals(
                "PasswordResetRequest[REDACTED]",
                request.toString()
        );

        assertFalse(request.toString().contains(NEW_PASSWORD));
        assertFalse(request.toString().contains(proof.token()));
        assertFalse(request.toString().contains(email));
    }
}
