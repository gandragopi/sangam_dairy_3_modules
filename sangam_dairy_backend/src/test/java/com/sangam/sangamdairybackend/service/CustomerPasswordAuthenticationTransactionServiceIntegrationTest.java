package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.CustomerPasswordLoginAttempt;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerPasswordLoginAttemptRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;
import java.util.Locale;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;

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
class CustomerPasswordAuthenticationTransactionServiceIntegrationTest {

    private static final String PHONE = "9000000098";

    private static final String PASSWORD =
            "SecurePasswordLogin@2026";

    private static final String WRONG_PASSWORD =
            "IncorrectPassword@2026";

    @Autowired
    private CustomerPasswordAuthenticationTransactionService
            authenticationService;

    @Autowired
    private CustomerPasswordSecurityService
            passwordSecurityService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerPasswordLoginAttemptRepository
            attemptRepository;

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

        email = "password-login-"
                + UUID.randomUUID()
                + "@example.test";

        assertFalse(
                customerRepository.existsByPhone(PHONE),
                "Test fixture phone is already in use."
        );

        customerId = transactionTemplate.execute(status -> {

            Customer customer = new Customer();

            customer.setName("Password Login Test Customer");
            customer.setEmail(email);
            customer.setPhone(PHONE);
            customer.setActive(true);

            customer.setPassword(
                    passwordSecurityService
                            .encodeNewPassword(PASSWORD)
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
        }
    }

    private Optional<CustomerLoginService.LoginResult>
    emailLogin(String password) {

        return authenticationService.authenticate(
                CustomerOtpChannel.EMAIL,
                email,
                password
        );
    }

    private Optional<CustomerLoginService.LoginResult>
    mobileLogin(String password) {

        return authenticationService.authenticate(
                CustomerOtpChannel.MOBILE,
                PHONE,
                password
        );
    }

    private CustomerPasswordLoginAttempt attempt() {

        return attemptRepository
                .findById(customerId)
                .orElseThrow();
    }

    private void failTimes(int count) {

        for (int i = 0; i < count; i++) {

            assertTrue(
                    emailLogin(WRONG_PASSWORD).isEmpty()
            );
        }
    }

    private void updateCustomer(
            java.util.function.Consumer<Customer> updater) {

        transactionTemplate.executeWithoutResult(status -> {

            Customer customer =
                    customerRepository
                            .findCustomerByIdForUpdate(customerId)
                            .orElseThrow();

            updater.accept(customer);

            customerRepository.saveAndFlush(customer);
        });
    }

    @Test
    void verifiedEmailPasswordLoginSucceeds() {

        CustomerLoginService.LoginResult result =
                emailLogin(PASSWORD).orElseThrow();

        assertTrue(result.success());
        assertEquals(customerId, result.customerId());
        assertEquals(email, result.email());
        assertEquals(PHONE, result.phone());
        assertEquals("Bearer", result.tokenType());
        assertEquals(3600L, result.expiresIn());
        assertNotNull(result.token());

        Jwt jwt = jwtDecoder.decode(result.token());

        assertEquals(customerId, jwt.getSubject());

        assertEquals(
                "customer",
                jwt.getClaimAsString("scope")
        );

        assertEquals(
                0L,
                ((Number) jwt.getClaim("tokenVersion"))
                        .longValue()
        );
    }

    @Test
    void verifiedMobilePasswordLoginSucceeds() {

        CustomerLoginService.LoginResult result =
                mobileLogin(PASSWORD).orElseThrow();

        assertTrue(result.success());

        assertEquals(
                customerId,
                jwtDecoder.decode(result.token()).getSubject()
        );
    }

    @Test
    void emailNormalizationIsSupported() {

        assertTrue(
                authenticationService.authenticate(
                        CustomerOtpChannel.EMAIL,
                        " " + email.toUpperCase(Locale.ROOT) + " ",
                        PASSWORD
                ).isPresent()
        );
    }

    @Test
    void internationalMobileFormatIsSupported() {

        assertTrue(
                authenticationService.authenticate(
                        CustomerOtpChannel.MOBILE,
                        "+91" + PHONE,
                        PASSWORD
                ).isPresent()
        );
    }

    @Test
    void incorrectPasswordCommitsFailureCounter() {

        assertTrue(
                emailLogin(WRONG_PASSWORD).isEmpty()
        );

        assertEquals(1, attempt().getFailedAttempts());
        assertNotNull(attempt().getLastFailedAt());
    }

    @Test
    void emailAndMobileShareFailureCounter() {

        assertTrue(
                emailLogin(WRONG_PASSWORD).isEmpty()
        );

        assertTrue(
                mobileLogin(WRONG_PASSWORD).isEmpty()
        );

        assertEquals(2, attempt().getFailedAttempts());
    }

    @Test
    void fourFailuresDoNotBlockCorrectPassword() {

        failTimes(4);

        assertEquals(4, attempt().getFailedAttempts());

        assertTrue(emailLogin(PASSWORD).isPresent());

        assertEquals(0, attempt().getFailedAttempts());
    }

    @Test
    void fifthFailureLocksAccount() {

        failTimes(5);

        assertEquals(5, attempt().getFailedAttempts());
        assertNotNull(attempt().getLockedUntil());

        assertTrue(
                attempt().getLockedUntil()
                        .isAfter(Instant.now())
        );
    }

    @Test
    void lockedAccountRejectsCorrectEmailPassword() {

        failTimes(5);

        assertTrue(emailLogin(PASSWORD).isEmpty());

        assertEquals(5, attempt().getFailedAttempts());
    }

    @Test
    void lockedAccountRejectsCorrectMobilePassword() {

        failTimes(5);

        assertTrue(mobileLogin(PASSWORD).isEmpty());

        assertEquals(5, attempt().getFailedAttempts());
    }

    @Test
    void lockedAccountAttemptsDoNotExtendLockout() {

        failTimes(5);

        Instant lockedUntil = attempt().getLockedUntil();

        assertTrue(
                mobileLogin(WRONG_PASSWORD).isEmpty()
        );

        assertEquals(
                lockedUntil,
                attempt().getLockedUntil()
        );

        assertEquals(5, attempt().getFailedAttempts());
    }

    @Test
    void expiredLockoutAllowsCorrectPassword() {

        failTimes(5);

        jdbcTemplate.update(
                """
                UPDATE public.customer_password_login_attempts
                SET window_started_at =
                        window_started_at - INTERVAL '16 minutes',
                    last_failed_at =
                        last_failed_at - INTERVAL '16 minutes',
                    locked_until =
                        locked_until - INTERVAL '16 minutes',
                    updated_at =
                        updated_at - INTERVAL '16 minutes'
                WHERE customer_id = ?
                """,
                customerId
        );

        assertTrue(emailLogin(PASSWORD).isPresent());

        assertEquals(0, attempt().getFailedAttempts());
        assertNull(attempt().getLockedUntil());
    }

    @Test
    void successfulMobileLoginResetsEmailFailures() {

        failTimes(3);

        assertTrue(mobileLogin(PASSWORD).isPresent());

        CustomerPasswordLoginAttempt attempt = attempt();

        assertEquals(0, attempt.getFailedAttempts());
        assertNull(attempt.getWindowStartedAt());
        assertNull(attempt.getLastFailedAt());
        assertNull(attempt.getLockedUntil());
    }

    @Test
    void unknownEmailDoesNotCreateFailureRecord() {

        assertTrue(
                authenticationService.authenticate(
                        CustomerOtpChannel.EMAIL,
                        "unknown-" + UUID.randomUUID()
                                + "@example.test",
                        PASSWORD
                ).isEmpty()
        );

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void unknownMobileIsRejected() {

        assertFalse(
                customerRepository.existsByPhone("9000000099")
        );

        assertTrue(
                authenticationService.authenticate(
                        CustomerOtpChannel.MOBILE,
                        "9000000099",
                        PASSWORD
                ).isEmpty()
        );
    }

    @Test
    void inactiveAccountIsRejected() {

        updateCustomer(customer ->
                customer.setActive(false)
        );

        assertTrue(emailLogin(PASSWORD).isEmpty());
        assertTrue(mobileLogin(PASSWORD).isEmpty());

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void unverifiedEmailCannotAuthenticate() {

        updateCustomer(customer -> {

            customer.setEmailVerified(false);
            customer.setEmailVerifiedAt(null);
        });

        assertTrue(emailLogin(PASSWORD).isEmpty());

        CustomerLoginService.LoginResult result =
                mobileLogin(PASSWORD).orElseThrow();

        assertNull(result.email());
    }

    @Test
    void unverifiedMobileCannotAuthenticate() {

        updateCustomer(customer -> {

            customer.setMobileVerified(false);
            customer.setMobileVerifiedAt(null);
        });

        assertTrue(mobileLogin(PASSWORD).isEmpty());

        CustomerLoginService.LoginResult result =
                emailLogin(PASSWORD).orElseThrow();

        assertNull(result.phone());

        Jwt jwt = jwtDecoder.decode(result.token());

        assertNull(jwt.getClaimAsString("phone"));
    }

    @Test
    void plaintextPasswordIsNeverAccepted() {

        updateCustomer(customer ->
                customer.setPassword(PASSWORD)
        );

        assertTrue(emailLogin(PASSWORD).isEmpty());

        assertEquals(1, attempt().getFailedAttempts());

        assertEquals(
                PASSWORD,
                customerRepository.findById(customerId)
                        .orElseThrow()
                        .getPassword()
        );
    }

    @Test
    void legacyBcryptPasswordRemainsSupported() {

        String legacyHash =
                new BCryptPasswordEncoder(10)
                        .encode(PASSWORD);

        updateCustomer(customer ->
                customer.setPassword(legacyHash)
        );

        assertTrue(emailLogin(PASSWORD).isPresent());
    }

    @Test
    void nullPasswordIsRejectedAndCounted() {

        assertTrue(emailLogin(null).isEmpty());

        assertEquals(1, attempt().getFailedAttempts());
    }

    @Test
    void oversizedPasswordIsRejectedAndCounted() {

        assertTrue(
                emailLogin("a".repeat(73)).isEmpty()
        );

        assertEquals(1, attempt().getFailedAttempts());
    }

    @Test
    void passwordWhitespaceIsNotTrimmed() {

        assertTrue(
                emailLogin(" " + PASSWORD + " ").isEmpty()
        );

        assertEquals(1, attempt().getFailedAttempts());
    }

    @Test
    void malformedIdentifierIsRejected() {

        assertTrue(
                authenticationService.authenticate(
                        CustomerOtpChannel.EMAIL,
                        "invalid-email",
                        PASSWORD
                ).isEmpty()
        );

        assertTrue(
                authenticationService.authenticate(
                        CustomerOtpChannel.MOBILE,
                        "123",
                        PASSWORD
                ).isEmpty()
        );

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void nullChannelIsRejected() {

        assertTrue(
                authenticationService.authenticate(
                        null,
                        email,
                        PASSWORD
                ).isEmpty()
        );
    }

    @Test
    void failedAttemptSurvivesOuterTransactionRollback() {

        transactionTemplate.executeWithoutResult(status -> {

            assertTrue(
                    emailLogin(WRONG_PASSWORD).isEmpty()
            );

            status.setRollbackOnly();
        });

        assertEquals(1, attempt().getFailedAttempts());
    }

    @Test
    void concurrentFailuresCannotExceedFiveAttempts()
            throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(6);

        CountDownLatch ready = new CountDownLatch(6);

        CountDownLatch start = new CountDownLatch(1);

        List<Future<Boolean>> futures = new ArrayList<>();

        try {

            for (int i = 0; i < 6; i++) {

                final CustomerOtpChannel channel =
                        i % 2 == 0
                                ? CustomerOtpChannel.EMAIL
                                : CustomerOtpChannel.MOBILE;

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(10, TimeUnit.SECONDS)) {

                        throw new IllegalStateException(
                                "Concurrent test start timed out."
                        );
                    }

                    String destination =
                            channel == CustomerOtpChannel.EMAIL
                                    ? email
                                    : PHONE;

                    return authenticationService.authenticate(
                            channel,
                            destination,
                            WRONG_PASSWORD
                    ).isEmpty();
                }));
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS)
            );

            start.countDown();

            for (Future<Boolean> future : futures) {

                assertTrue(
                        future.get(30, TimeUnit.SECONDS)
                );
            }

            assertEquals(5, attempt().getFailedAttempts());

            assertNotNull(attempt().getLockedUntil());

            assertTrue(emailLogin(PASSWORD).isEmpty());

        } finally {

            start.countDown();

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
    void loginResultDoesNotExposeTokenInToString() {

        CustomerLoginService.LoginResult result =
                emailLogin(PASSWORD).orElseThrow();

        assertEquals(
                "LoginResult[REDACTED]",
                result.toString()
        );

        assertFalse(
                result.toString().contains(result.token())
        );

        assertFalse(
                result.toString().contains(email)
        );
    }
}
