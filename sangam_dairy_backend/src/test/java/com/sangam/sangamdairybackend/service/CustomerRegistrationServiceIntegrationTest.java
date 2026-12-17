package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerAuthOtpChallengeRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerRegistrationServiceIntegrationTest {

    private static final String PHONE = "9000000094";

    private static final String MOBILE = "+919000000094";

    private static final String PASSWORD =
            "SecureTestPassword@2026";

    @Autowired
    private CustomerRegistrationService registrationService;

    @Autowired
    private CustomerAuthOtpTransactionService otpService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerAuthOtpChallengeRepository challengeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String email;

    private boolean fixtureReserved;

    @BeforeEach
    void setUp() {

        fixtureReserved = false;

        email = "registration-" + UUID.randomUUID()
                + "@example.test";

        Integer existing = jdbcTemplate.queryForObject(
                """
                SELECT
                    (SELECT COUNT(*) FROM public.customers
                     WHERE phone = ? OR email = ?)
                    +
                    (SELECT COUNT(*)
                     FROM public.customer_auth_otp_challenges
                     WHERE destination IN (?, ?))
                    +
                    (SELECT COUNT(*)
                     FROM public.customer_auth_otp_locks
                     WHERE destination IN (?, ?))
                """,
                Integer.class,
                PHONE, email,
                MOBILE, email,
                MOBILE, email
        );

        assertEquals(
                0,
                existing,
                "Registration test fixtures must be unused."
        );

        fixtureReserved = true;
    }

    @AfterEach
    void cleanUp() {

        if (!fixtureReserved) {
            return;
        }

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
                DELETE FROM public.customers
                WHERE phone = ?
                  AND (email IS NULL OR email = ?)
                """,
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

    private record Proof(
            UUID challengeId,
            String token) {

        @Override
        public String toString() {

            return "Proof[REDACTED]";
        }
    }

    private Proof createProof(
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

        return new Proof(
                verified.challengeId(),
                verified.verificationToken()
        );
    }

    private Proof emailProof() {

        return createProof(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                email
        );
    }

    private Proof mobileProof() {

        return createProof(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION,
                MOBILE
        );
    }

    private CustomerRegistrationService.RegistrationRequest
    request(
            CustomerOtpChannel channel,
            String requestedEmail,
            String requestedMobile,
            String password,
            Proof emailProof,
            Proof mobileProof) {

        return new CustomerRegistrationService.RegistrationRequest(
                channel,
                "Test Customer",
                requestedEmail,
                requestedMobile,
                password,
                emailProof == null
                        ? null : emailProof.challengeId(),
                emailProof == null
                        ? null : emailProof.token(),
                mobileProof == null
                        ? null : mobileProof.challengeId(),
                mobileProof == null
                        ? null : mobileProof.token()
        );
    }

    private void assertConsumed(Proof proof) {

        var challenge = challengeRepository
                .findById(proof.challengeId())
                .orElseThrow();

        assertNotNull(challenge.getConsumedAt());
    }

    private void assertNotConsumed(Proof proof) {

        var challenge = challengeRepository
                .findById(proof.challengeId())
                .orElseThrow();

        assertNull(challenge.getConsumedAt());
    }

    private void assertNoCustomer() {

        assertTrue(
                customerRepository.findByPhone(PHONE).isEmpty()
        );
    }

    private void assertStatus(
            HttpStatus expected,
            Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                expected,
                exception.getStatusCode()
        );
    }

    @Test
    void mobileRegistrationCreatesVerifiedCustomer() {

        Proof mobile = mobileProof();

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.MOBILE,
                        null,
                        MOBILE,
                        PASSWORD,
                        null,
                        mobile
                )
        );

        assertTrue(result.success());

        assertTrue(result.mobileVerified());

        assertFalse(result.emailVerified());

        var customer = customerRepository
                .findById(result.customerId())
                .orElseThrow();

        assertEquals(PHONE, customer.getPhone());

        assertNull(customer.getEmail());

        assertTrue(customer.isMobileVerified());

        assertNotNull(customer.getMobileVerifiedAt());

        assertFalse(customer.isEmailVerified());

        assertNull(customer.getEmailVerifiedAt());

        assertTrue(customer.getActive());

        assertEquals(0L, customer.getTokenVersion());

        assertNotNull(customer.getPasswordChangedAt());

        assertConsumed(mobile);
    }

    @Test
    void emailRegistrationRequiresAndConsumesBothProofs() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.EMAIL,
                        email,
                        MOBILE,
                        PASSWORD,
                        emailVerification,
                        mobileVerification
                )
        );

        assertTrue(result.success());

        assertTrue(result.emailVerified());

        assertTrue(result.mobileVerified());

        var customer = customerRepository
                .findById(result.customerId())
                .orElseThrow();

        assertEquals(email, customer.getEmail());

        assertEquals(PHONE, customer.getPhone());

        assertTrue(customer.isEmailVerified());

        assertNotNull(customer.getEmailVerifiedAt());

        assertTrue(customer.isMobileVerified());

        assertNotNull(customer.getMobileVerifiedAt());

        assertConsumed(emailVerification);

        assertConsumed(mobileVerification);
    }

    @Test
    void mobileRegistrationCanIncludeVerifiedEmail() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.MOBILE,
                        email,
                        MOBILE,
                        PASSWORD,
                        emailVerification,
                        mobileVerification
                )
        );

        assertTrue(result.success());

        assertTrue(result.emailVerified());

        assertTrue(result.mobileVerified());

        assertConsumed(emailVerification);

        assertConsumed(mobileVerification);
    }

    @Test
    void passwordIsStoredUsingBcryptStrengthTwelve() {

        Proof mobile = mobileProof();

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.MOBILE,
                        null,
                        MOBILE,
                        PASSWORD,
                        null,
                        mobile
                )
        );

        var customer = customerRepository
                .findById(result.customerId())
                .orElseThrow();

        String encoded = customer.getPassword();

        assertNotEquals(PASSWORD, encoded);

        assertTrue(
                encoded.matches(
                        "^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$"
                )
        );

        assertTrue(
                new BCryptPasswordEncoder()
                        .matches(PASSWORD, encoded)
        );
    }

    @Test
    void missingMobileProofPreventsEmailRegistration() {

        Proof emailVerification = emailProof();

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.EMAIL,
                                email,
                                MOBILE,
                                PASSWORD,
                                emailVerification,
                                null
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(emailVerification);
    }

    @Test
    void missingEmailProofPreventsEmailRegistration() {

        Proof mobileVerification = mobileProof();

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.EMAIL,
                                email,
                                MOBILE,
                                PASSWORD,
                                null,
                                mobileVerification
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(mobileVerification);
    }

    @Test
    void mobileRegistrationCannotClaimUnverifiedEmail() {

        Proof mobileVerification = mobileProof();

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.MOBILE,
                                email,
                                MOBILE,
                                PASSWORD,
                                null,
                                mobileVerification
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(mobileVerification);
    }

    @Test
    void invalidMobileTokenRollsBackEmailTokenConsumption() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        String invalidToken =
                "A".repeat(43).equals(
                        mobileVerification.token()
                )
                ? "B".repeat(42) + "A"
                : "A".repeat(43);

        Proof invalidMobile = new Proof(
                mobileVerification.challengeId(),
                invalidToken
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.EMAIL,
                                email,
                                MOBILE,
                                PASSWORD,
                                emailVerification,
                                invalidMobile
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(emailVerification);

        assertNotConsumed(mobileVerification);

        // Both valid proofs must still work after rollback.

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.EMAIL,
                        email,
                        MOBILE,
                        PASSWORD,
                        emailVerification,
                        mobileVerification
                )
        );

        assertTrue(result.success());

        assertConsumed(emailVerification);

        assertConsumed(mobileVerification);
    }

    @Test
    void consumedRegistrationTokenCannotBeReused() {

        Proof mobile = mobileProof();

        var registration = request(
                CustomerOtpChannel.MOBILE,
                null,
                MOBILE,
                PASSWORD,
                null,
                mobile
        );

        assertTrue(
                registrationService.register(
                        registration
                ).success()
        );

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        registration
                )
        );

        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.customers
                WHERE phone = ?
                """,
                Integer.class,
                PHONE
        );

        assertEquals(1, count);
    }

    @Test
    void weakPasswordDoesNotConsumeVerificationToken() {

        Proof mobile = mobileProof();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.MOBILE,
                                null,
                                MOBILE,
                                "weak",
                                null,
                                mobile
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(mobile);
    }

    @Test
    void emailRegistrationWithoutEmailIsRejected() {

        Proof mobile = mobileProof();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.EMAIL,
                                null,
                                MOBILE,
                                PASSWORD,
                                null,
                                mobile
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(mobile);
    }

    @Test
    void mobileNumberIsNormalizedBeforeAccountCreation() {

        Proof mobile = mobileProof();

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.MOBILE,
                        null,
                        " 9000000094 ",
                        PASSWORD,
                        null,
                        mobile
                )
        );

        var customer = customerRepository
                .findById(result.customerId())
                .orElseThrow();

        assertEquals(PHONE, customer.getPhone());

        assertConsumed(mobile);
    }

    @Test
    void emailAddressIsNormalizedBeforeAccountCreation() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        var result = registrationService.register(
                request(
                        CustomerOtpChannel.EMAIL,
                        " " + email.toUpperCase(
                                java.util.Locale.ROOT
                        ) + " ",
                        MOBILE,
                        PASSWORD,
                        emailVerification,
                        mobileVerification
                )
        );

        var customer = customerRepository
                .findById(result.customerId())
                .orElseThrow();

        assertEquals(email, customer.getEmail());

        assertConsumed(emailVerification);

        assertConsumed(mobileVerification);
    }

    @Test
    void outerTransactionRollbackRestoresBothTokens() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(15);

        transaction.executeWithoutResult(status -> {

            var result = registrationService.register(
                    request(
                            CustomerOtpChannel.EMAIL,
                            email,
                            MOBILE,
                            PASSWORD,
                            emailVerification,
                            mobileVerification
                    )
            );

            assertTrue(result.success());

            status.setRollbackOnly();
        });

        assertNoCustomer();

        assertNotConsumed(emailVerification);

        assertNotConsumed(mobileVerification);
    }

    @Test
    void registrationRequestRedactsSensitiveInformation() {

        Proof mobile = mobileProof();

        var registration = request(
                CustomerOtpChannel.MOBILE,
                null,
                MOBILE,
                PASSWORD,
                null,
                mobile
        );

        assertEquals(
                "RegistrationRequest[REDACTED]",
                registration.toString()
        );

        assertFalse(
                registration.toString().contains(PASSWORD)
        );

        assertFalse(
                registration.toString().contains(mobile.token())
        );

        assertFalse(
                registration.toString().contains(MOBILE)
        );
    }

    @Test
    void concurrentRegistrationCreatesOnlyOneAccount()
            throws Exception {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        var registration = request(
                CustomerOtpChannel.EMAIL,
                email,
                MOBILE,
                PASSWORD,
                emailVerification,
                mobileVerification
        );

        var executor =
                java.util.concurrent.Executors
                        .newFixedThreadPool(2);

        var ready =
                new java.util.concurrent.CountDownLatch(2);

        var start =
                new java.util.concurrent.CountDownLatch(1);

        java.util.concurrent.Callable<Integer> operation = () -> {

            ready.countDown();

            if (!start.await(
                    10,
                    java.util.concurrent.TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrent test start timed out."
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
                            registrationService.register(
                                    registration
                            );

                    assertTrue(result.success());

                    return 200;
                });

            } catch (ResponseStatusException exception) {

                return exception.getStatusCode().value();
            }
        };

        try {

            var first = executor.submit(operation);

            var second = executor.submit(operation);

            assertTrue(
                    ready.await(
                            10,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );

            start.countDown();

            int firstStatus = first.get(
                    30,
                    java.util.concurrent.TimeUnit.SECONDS
            );

            int secondStatus = second.get(
                    30,
                    java.util.concurrent.TimeUnit.SECONDS
            );

            assertEquals(
                    java.util.List.of(200, 401),
                    java.util.stream.Stream
                            .of(firstStatus, secondStatus)
                            .sorted()
                            .toList()
            );

            Integer count = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.customers
                    WHERE phone = ?
                    """,
                    Integer.class,
                    PHONE
            );

            assertEquals(1, count);

            assertConsumed(emailVerification);

            assertConsumed(mobileVerification);

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );
        }
    }

    @Test
    void expiredMobileVerificationRollsBackEmailConsumption() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        int updated = jdbcTemplate.update(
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
                  AND channel = 'MOBILE'
                  AND destination = ?
                  AND consumed_at IS NULL
                """,
                mobileVerification.challengeId(),
                MOBILE
        );

        assertEquals(1, updated);

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.EMAIL,
                                email,
                                MOBILE,
                                PASSWORD,
                                emailVerification,
                                mobileVerification
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(emailVerification);

        assertNotConsumed(mobileVerification);
    }

    @Test
    void emailVerificationCannotReplaceMobileVerification() {

        Proof emailVerification = emailProof();

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> registrationService.register(
                        request(
                                CustomerOtpChannel.EMAIL,
                                email,
                                MOBILE,
                                PASSWORD,
                                emailVerification,
                                emailVerification
                        )
                )
        );

        assertNoCustomer();

        assertNotConsumed(emailVerification);
    }

    @Test
    void databaseInsertionFailureRestoresVerificationTokens() {

        Proof emailVerification = emailProof();

        Proof mobileVerification = mobileProof();

        var registration = request(
                CustomerOtpChannel.EMAIL,
                email,
                MOBILE,
                PASSWORD,
                emailVerification,
                mobileVerification
        );

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(15);

        assertStatus(
                HttpStatus.CONFLICT,
                () -> transaction.executeWithoutResult(status -> {

                    jdbcTemplate.execute(
                            "SET LOCAL lock_timeout = '10s'"
                    );

                    jdbcTemplate.execute(
                            "SET LOCAL statement_timeout = '12s'"
                    );

                    jdbcTemplate.execute(
                            """
                            ALTER TABLE public.customers
                            ADD CONSTRAINT ck_test_registration_failure
                            CHECK (phone <> '9000000094')
                            """
                    );

                    registrationService.register(registration);
                })
        );

        assertNoCustomer();

        assertNotConsumed(emailVerification);

        assertNotConsumed(mobileVerification);

        Integer remainingConstraint =
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM pg_constraint
                        WHERE conname =
                            'ck_test_registration_failure'
                          AND conrelid =
                            'public.customers'::regclass
                        """,
                        Integer.class
                );

        assertEquals(0, remainingConstraint);

        // The original verification tokens must remain usable.

        var result =
                registrationService.register(registration);

        assertTrue(result.success());

        assertConsumed(emailVerification);

        assertConsumed(mobileVerification);
    }

}