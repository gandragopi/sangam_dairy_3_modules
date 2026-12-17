package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.CustomerAuthOtpChallenge;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.enums.CustomerOtpDeliveryStatus;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerAuthOtpChallengeRepository;
import com.sangam.sangamdairybackend.util.CustomerOtpSecurityUtil;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerAuthOtpTransactionServiceIntegrationTest {

    @Autowired
    private CustomerAuthOtpTransactionService service;

    @Autowired
    private CustomerAuthOtpChallengeRepository repository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerOtpSecurityUtil securityUtil;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String email;

    private String customerId;

    private static final String PHONE = "9000000093";

    private static final String MOBILE = "+919000000093";

    private boolean mobileFixtureReserved;

    @BeforeEach
    void setUp() {

        String suffix = UUID.randomUUID().toString();

        email = "otp-" + suffix + "@example.test";

        customerId = "TEST-" + suffix;

        mobileFixtureReserved = false;

        Long existingRecords = jdbcTemplate.queryForObject(
                """
                SELECT
                    (SELECT COUNT(*) FROM public.customers
                     WHERE phone = ?)
                    +
                    (SELECT COUNT(*)
                     FROM public.customer_auth_otp_challenges
                     WHERE channel = 'MOBILE'
                       AND destination = ?)
                    +
                    (SELECT COUNT(*)
                     FROM public.customer_auth_otp_locks
                     WHERE channel = 'MOBILE'
                       AND destination = ?)
                """,
                Long.class,
                PHONE,
                MOBILE,
                MOBILE
        );

        assertEquals(0L, existingRecords.longValue());

        mobileFixtureReserved = true;
    }

    @AfterEach
    void cleanUp() {

        if (email != null) {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_challenges
                    WHERE channel = 'EMAIL'
                      AND destination = ?
                    """,
                    email
            );

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = 'EMAIL'
                      AND destination = ?
                    """,
                    email
            );
        }

        if (mobileFixtureReserved) {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_challenges
                    WHERE channel = 'MOBILE'
                      AND destination = ?
                    """,
                    MOBILE
            );

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = 'MOBILE'
                      AND destination = ?
                    """,
                    MOBILE
            );
        }

        if (customerId != null) {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customers
                    WHERE id = ?
                    """,
                    customerId
            );
        }
    }

    private Customer createCustomer(
            boolean active,
            boolean emailVerified,
            boolean mobileVerified) {

        Customer customer = new Customer();

        customer.setId(customerId);
        customer.setName("OTP Integration Test");
        customer.setEmail(email);
        customer.setPhone(PHONE);
        customer.setActive(active);

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        customer.setEmailVerified(emailVerified);

        customer.setEmailVerifiedAt(
                emailVerified ? now : null
        );

        customer.setMobileVerified(mobileVerified);

        customer.setMobileVerifiedAt(
                mobileVerified ? now : null
        );

        return customerRepository.saveAndFlush(customer);
    }

    private CustomerAuthOtpTransactionService.PreparedOtp
    prepareEmailRegistration() {

        return service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                email
        ).orElseThrow();
    }

    private CustomerAuthOtpChallenge load(UUID id) {

        return repository.findById(id).orElseThrow();
    }

    private boolean markDelivered(
            CustomerAuthOtpTransactionService.PreparedOtp otp) {

        return service.markDelivered(
                otp.challengeId(),
                otp.channel(),
                otp.purpose(),
                otp.destination()
        );
    }

    private boolean markFailed(
            CustomerAuthOtpTransactionService.PreparedOtp otp) {

        return service.markDeliveryFailed(
                otp.challengeId(),
                otp.channel(),
                otp.purpose(),
                otp.destination()
        );
    }

    private void assertRateLimited(Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                exception.getStatusCode()
        );
    }

    private void ageChallenge(
            UUID challengeId,
            int seconds) {

        int updated = jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at =
                        created_at - (? * interval '1 second'),
                    expires_at =
                        expires_at - (? * interval '1 second'),
                    resend_available_at =
                        resend_available_at - (? * interval '1 second')
                WHERE challenge_id = ?
                  AND delivery_status = 'PENDING'
                  AND invalidated_at IS NULL
                """,
                seconds,
                seconds,
                seconds,
                challengeId
        );

        assertEquals(1, updated);
    }

    @Test
    void emailRegistrationCreatesSecurePendingChallenge() {

        var prepared = prepareEmailRegistration();

        var challenge = load(prepared.challengeId());

        assertEquals(email, challenge.getDestination());

        assertNull(challenge.getCustomerId());

        assertEquals(
                CustomerOtpDeliveryStatus.PENDING,
                challenge.getDeliveryStatus()
        );

        assertEquals(0, challenge.getFailedAttempts());

        assertEquals(5, challenge.getMaxAttempts());

        assertTrue(prepared.otp().matches("[0-9]{6}"));

        assertNotEquals(
                prepared.otp(),
                challenge.getOtpHash()
        );

        assertTrue(
                challenge.getOtpHash().matches("[0-9a-f]{64}")
        );

        assertTrue(
                securityUtil.matchesChallengeOtp(
                        challenge.getChallengeId(),
                        challenge.getChannel(),
                        challenge.getPurpose(),
                        challenge.getDestination(),
                        null,
                        prepared.otp(),
                        challenge.getOtpHash()
                )
        );

        assertEquals(
                challenge.getCreatedAt().plusSeconds(300),
                challenge.getExpiresAt()
        );

        assertEquals(
                challenge.getCreatedAt().plusSeconds(60),
                challenge.getResendAvailableAt()
        );

        assertEquals(
                "PreparedOtp[REDACTED]",
                prepared.toString()
        );

        assertNull(challenge.getDeliveredAt());
        assertNull(challenge.getVerifiedAt());
        assertNull(challenge.getConsumedAt());
    }

    @Test
    void mobileRegistrationNormalizesDestination() {

        var prepared = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION,
                PHONE
        ).orElseThrow();

        var challenge = load(prepared.challengeId());

        assertEquals(MOBILE, challenge.getDestination());

        assertNull(challenge.getCustomerId());

        assertEquals(
                CustomerOtpDeliveryStatus.PENDING,
                challenge.getDeliveryStatus()
        );
    }

    @Test
    void registeredEmailCannotCreateRegistrationChallenge() {

        createCustomer(true, false, false);

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        email
                ).isEmpty()
        );
    }

    @Test
    void registeredMobileCannotCreateRegistrationChallenge() {

        createCustomer(true, false, false);

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_REGISTRATION,
                        PHONE
                ).isEmpty()
        );
    }

    @Test
    void verifiedActiveEmailCanCreateLoginChallenge() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertEquals(
                customerId,
                load(prepared.challengeId()).getCustomerId()
        );
    }

    @Test
    void verifiedActiveMobileCanCreateLoginChallenge() {

        createCustomer(true, false, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                PHONE
        ).orElseThrow();

        assertEquals(
                customerId,
                load(prepared.challengeId()).getCustomerId()
        );
    }

    @Test
    void unverifiedAccountCannotCreateLoginChallenge() {

        createCustomer(true, false, false);

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        email
                ).isEmpty()
        );

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        PHONE
                ).isEmpty()
        );
    }

    @Test
    void inactiveAccountCannotCreateLoginChallenge() {

        createCustomer(false, true, true);

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        email
                ).isEmpty()
        );

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        PHONE
                ).isEmpty()
        );
    }

    @Test
    void unknownAccountCannotCreatePasswordResetChallenge() {

        assertTrue(
                service.prepareOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.PASSWORD_RESET,
                        email
                ).isEmpty()
        );
    }

    @Test
    void verifiedAccountCanCreatePasswordResetChallenge() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                email
        ).orElseThrow();

        assertEquals(
                customerId,
                load(prepared.challengeId()).getCustomerId()
        );
    }

    @Test
    void immediateResendIsRateLimited() {

        prepareEmailRegistration();

        assertRateLimited(
                () -> prepareEmailRegistration()
        );
    }

    @Test
    void accountCooldownAppliesAcrossChannels() {

        createCustomer(true, true, true);

        service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertRateLimited(
                () -> service.prepareOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        PHONE
                )
        );
    }

    @Test
    void resendAfterCooldownInvalidatesPreviousChallenge() {

        var first = prepareEmailRegistration();

        ageChallenge(first.challengeId(), 61);

        var second = prepareEmailRegistration();

        assertNotEquals(
                first.challengeId(),
                second.challengeId()
        );

        assertNotNull(
                load(first.challengeId()).getInvalidatedAt()
        );

        assertNull(
                load(second.challengeId()).getInvalidatedAt()
        );

        assertFalse(markDelivered(first));
    }

    @Test
    void fourthRequestWithinFifteenMinutesIsRejected() {

        for (int i = 0; i < 3; i++) {

            var prepared = prepareEmailRegistration();

            ageChallenge(
                    prepared.challengeId(),
                    (3 - i) * 70
            );
        }

        assertRateLimited(
                () -> prepareEmailRegistration()
        );
    }

    @Test
    void sixthRequestWithinOneHourIsRejected() {

        for (int i = 0; i < 5; i++) {

            var prepared = prepareEmailRegistration();

            ageChallenge(
                    prepared.challengeId(),
                    1500 + (5 - i) * 120
            );
        }

        assertRateLimited(
                () -> prepareEmailRegistration()
        );
    }

    @Test
    void successfulDeliveryUpdatesPendingChallenge() {

        var prepared = prepareEmailRegistration();

        assertTrue(markDelivered(prepared));

        var challenge = load(prepared.challengeId());

        assertEquals(
                CustomerOtpDeliveryStatus.DELIVERED,
                challenge.getDeliveryStatus()
        );

        assertNotNull(challenge.getDeliveredAt());

        assertNull(challenge.getInvalidatedAt());

        assertFalse(markDelivered(prepared));

        assertFalse(markFailed(prepared));
    }

    @Test
    void failedDeliveryInvalidatesPendingChallenge() {

        var prepared = prepareEmailRegistration();

        assertTrue(markFailed(prepared));

        var challenge = load(prepared.challengeId());

        assertEquals(
                CustomerOtpDeliveryStatus.FAILED,
                challenge.getDeliveryStatus()
        );

        assertNotNull(challenge.getInvalidatedAt());

        assertNull(challenge.getDeliveredAt());

        assertFalse(markDelivered(prepared));

        assertFalse(markFailed(prepared));
    }

    @Test
    void expiredPendingChallengeCannotBeMarkedDelivered() {

        var prepared = prepareEmailRegistration();

        ageChallenge(prepared.challengeId(), 301);

        assertFalse(markDelivered(prepared));

        var challenge = load(prepared.challengeId());

        assertEquals(
                CustomerOtpDeliveryStatus.FAILED,
                challenge.getDeliveryStatus()
        );

        assertNotNull(challenge.getInvalidatedAt());

        assertNull(challenge.getDeliveredAt());
    }

    @Test
    void wrongPurposeCannotUpdateDeliveryState() {

        var prepared = prepareEmailRegistration();

        assertFalse(
                service.markDelivered(
                        prepared.challengeId(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        email
                )
        );

        assertEquals(
                CustomerOtpDeliveryStatus.PENDING,
                load(prepared.challengeId()).getDeliveryStatus()
        );
    }

    @Test
    void invalidChannelPurposeCombinationIsRejected() {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.prepareOtp(
                                CustomerOtpChannel.EMAIL,
                                CustomerOtpPurpose.MOBILE_LOGIN,
                                email
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );
    }


    private CustomerAuthOtpTransactionService.VerificationResult
    verify(
            CustomerAuthOtpTransactionService.PreparedOtp prepared,
            String otp) {

        return service.verifyOtp(
                prepared.challengeId(),
                prepared.channel(),
                prepared.purpose(),
                prepared.destination(),
                otp
        );
    }

    private CustomerAuthOtpTransactionService.PreparedOtp
    prepareDeliveredEmailRegistration() {

        var prepared = prepareEmailRegistration();

        assertTrue(markDelivered(prepared));

        return prepared;
    }

    private String incorrectOtp(
            CustomerAuthOtpTransactionService.PreparedOtp prepared) {

        return "000000".equals(prepared.otp())
                ? "111111"
                : "000000";
    }

    private void assertRejected(
            CustomerAuthOtpTransactionService.VerificationResult result) {

        assertFalse(result.verified());

        assertNull(result.challengeId());

        assertNull(result.verificationToken());

        assertNull(result.verificationTokenExpiresAt());
    }

    @Test
    void correctOtpGeneratesSecureVerificationToken() {

        var prepared = prepareDeliveredEmailRegistration();

        var result = verify(prepared, prepared.otp());

        assertTrue(result.verified());

        assertEquals(
                prepared.challengeId(),
                result.challengeId()
        );

        assertNotNull(result.verificationToken());

        assertTrue(
                result.verificationToken()
                        .matches("[A-Za-z0-9_-]{43}")
        );

        var challenge = load(prepared.challengeId());

        assertNotNull(challenge.getVerifiedAt());

        assertNotNull(
                challenge.getVerificationTokenHash()
        );

        assertNotEquals(
                result.verificationToken(),
                challenge.getVerificationTokenHash()
        );

        assertTrue(
                securityUtil.matchesChallengeToken(
                        challenge.getChallengeId(),
                        challenge.getChannel(),
                        challenge.getPurpose(),
                        challenge.getDestination(),
                        challenge.getCustomerId(),
                        result.verificationToken(),
                        challenge.getVerificationTokenHash()
                )
        );

        assertEquals(
                challenge.getVerifiedAt().plusSeconds(600),
                result.verificationTokenExpiresAt()
        );

        assertEquals(
                result.verificationTokenExpiresAt(),
                challenge.getVerificationTokenExpiresAt()
        );

        assertNull(challenge.getConsumedAt());

        assertNull(challenge.getInvalidatedAt());

        assertEquals(
                "VerificationResult[REDACTED]",
                result.toString()
        );
    }

    @Test
    void incorrectOtpPersistsFailedAttempt() {

        var prepared = prepareDeliveredEmailRegistration();

        assertRejected(
                verify(prepared, incorrectOtp(prepared))
        );

        var challenge = load(prepared.challengeId());

        assertEquals(1, challenge.getFailedAttempts());

        assertNull(challenge.getVerifiedAt());

        assertNull(challenge.getVerificationTokenHash());

        assertNull(challenge.getInvalidatedAt());
    }

    @Test
    void fifthIncorrectOtpInvalidatesChallenge() {

        var prepared = prepareDeliveredEmailRegistration();

        for (int attempt = 1; attempt <= 5; attempt++) {

            assertRejected(
                    verify(
                            prepared,
                            incorrectOtp(prepared)
                    )
            );

            assertEquals(
                    attempt,
                    load(prepared.challengeId())
                            .getFailedAttempts()
            );
        }

        var challenge = load(prepared.challengeId());

        assertNotNull(challenge.getInvalidatedAt());

        assertNull(challenge.getVerifiedAt());

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertEquals(
                5,
                load(prepared.challengeId())
                        .getFailedAttempts()
        );
    }

    @Test
    void correctOtpAfterFourFailuresStillSucceeds() {

        var prepared = prepareDeliveredEmailRegistration();

        for (int attempt = 0; attempt < 4; attempt++) {

            assertRejected(
                    verify(
                            prepared,
                            incorrectOtp(prepared)
                    )
            );
        }

        assertTrue(
                verify(prepared, prepared.otp())
                        .verified()
        );

        var challenge = load(prepared.challengeId());

        assertEquals(4, challenge.getFailedAttempts());

        assertNotNull(challenge.getVerifiedAt());
    }

    @Test
    void verifiedOtpCannotBeReplayed() {

        var prepared = prepareDeliveredEmailRegistration();

        var first = verify(prepared, prepared.otp());

        assertTrue(first.verified());

        String originalHash =
                load(prepared.challengeId())
                        .getVerificationTokenHash();

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertEquals(
                originalHash,
                load(prepared.challengeId())
                        .getVerificationTokenHash()
        );
    }

    @Test
    void pendingDeliveryCannotBeVerified() {

        var prepared = prepareEmailRegistration();

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertNull(
                load(prepared.challengeId())
                        .getVerifiedAt()
        );
    }

    @Test
    void failedDeliveryCannotBeVerified() {

        var prepared = prepareEmailRegistration();

        assertTrue(markFailed(prepared));

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertNull(
                load(prepared.challengeId())
                        .getVerifiedAt()
        );
    }

    @Test
    void expiredDeliveredOtpCannotBeVerified() {

        var prepared = prepareDeliveredEmailRegistration();

        int updated = jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at =
                        created_at - interval '301 seconds',
                    expires_at =
                        expires_at - interval '301 seconds',
                    resend_available_at =
                        resend_available_at - interval '301 seconds',
                    delivered_at =
                        delivered_at - interval '301 seconds'
                WHERE challenge_id = ?
                """,
                prepared.challengeId()
        );

        assertEquals(1, updated);

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertNull(
                load(prepared.challengeId())
                        .getVerifiedAt()
        );
    }

    @Test
    void invalidatedOtpCannotBeVerified() {

        var prepared = prepareDeliveredEmailRegistration();

        int updated = jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET invalidated_at = CURRENT_TIMESTAMP
                WHERE challenge_id = ?
                """,
                prepared.challengeId()
        );

        assertEquals(1, updated);

        assertRejected(
                verify(prepared, prepared.otp())
        );
    }

    @Test
    void incorrectPurposeCannotVerifyOtp() {

        var prepared = prepareDeliveredEmailRegistration();

        assertRejected(
                service.verifyOtp(
                        prepared.challengeId(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_LOGIN,
                        email,
                        prepared.otp()
                )
        );

        assertEquals(
                0,
                load(prepared.challengeId())
                        .getFailedAttempts()
        );
    }

    @Test
    void incorrectDestinationCannotVerifyOtp() {

        var prepared = prepareDeliveredEmailRegistration();

        String otherEmail =
                "other-" + email;

        try {

            assertRejected(
                    service.verifyOtp(
                            prepared.challengeId(),
                            CustomerOtpChannel.EMAIL,
                            CustomerOtpPurpose.EMAIL_REGISTRATION,
                            otherEmail,
                            prepared.otp()
                    )
            );

            assertNull(
                    load(prepared.challengeId())
                            .getVerifiedAt()
            );

        } finally {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = 'EMAIL'
                      AND destination = ?
                    """,
                    otherEmail
            );
        }
    }

    @Test
    void unknownChallengeCannotBeVerified() {

        assertRejected(
                service.verifyOtp(
                        UUID.randomUUID(),
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        email,
                        "123456"
                )
        );
    }

    @Test
    void malformedOtpIsRejected() {

        var prepared = prepareDeliveredEmailRegistration();

        for (String invalid : new String[] {
                null,
                "",
                "12345",
                "1234567",
                "abcdef",
                " 123456"
        }) {

            assertRejected(
                    verify(prepared, invalid)
            );
        }

        assertEquals(
                0,
                load(prepared.challengeId())
                        .getFailedAttempts()
        );
    }

    @Test
    void mobileRegistrationOtpCanBeVerified() {

        var prepared = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        assertTrue(
                service.verifyOtp(
                        prepared.challengeId(),
                        prepared.channel(),
                        prepared.purpose(),
                        PHONE,
                        prepared.otp()
                ).verified()
        );
    }

    @Test
    void activeVerifiedEmailLoginOtpCanBeVerified() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        assertTrue(
                verify(prepared, prepared.otp())
                        .verified()
        );
    }

    @Test
    void activeVerifiedMobileLoginOtpCanBeVerified() {

        createCustomer(true, false, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        assertTrue(
                verify(prepared, prepared.otp())
                        .verified()
        );
    }

    @Test
    void deactivatedAccountCannotVerifyLoginOtp() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET active = false
                        WHERE id = ?
                        """,
                        customerId
                )
        );

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertNotNull(
                load(prepared.challengeId())
                        .getInvalidatedAt()
        );
    }

    @Test
    void revokedContactVerificationPreventsOtpVerification() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET email_verified = false,
                            email_verified_at = NULL
                        WHERE id = ?
                        """,
                        customerId
                )
        );

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertNotNull(
                load(prepared.challengeId())
                        .getInvalidatedAt()
        );
    }

    @Test
    void passwordResetOtpGeneratesVerificationToken() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var result = verify(prepared, prepared.otp());

        assertTrue(result.verified());

        assertNotNull(result.verificationToken());

        assertEquals(
                customerId,
                load(prepared.challengeId())
                        .getCustomerId()
        );
    }

    @Test
    void registrationOtpRejectedIfAccountAlreadyCreated() {

        var prepared = prepareDeliveredEmailRegistration();

        createCustomer(true, false, false);

        assertRejected(
                verify(prepared, prepared.otp())
        );

        assertNotNull(
                load(prepared.challengeId())
                        .getInvalidatedAt()
        );
    }



    @Autowired
    private org.springframework.transaction.PlatformTransactionManager
            transactionManager;

    private org.springframework.transaction.support.TransactionTemplate
    newTransaction() {

        var transaction =
                new org.springframework.transaction.support
                        .TransactionTemplate(transactionManager);

        transaction.setTimeout(15);

        return transaction;
    }

    private CustomerAuthOtpTransactionService.ConsumedVerification
    consume(
            CustomerAuthOtpTransactionService.PreparedOtp prepared,
            String token) {

        return newTransaction().execute(status ->

                service.consumeVerificationToken(
                        prepared.challengeId(),
                        prepared.channel(),
                        prepared.purpose(),
                        prepared.destination(),
                        token
                )
        );
    }

    private void assertTokenRejected(Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode()
        );

        assertEquals(
                "Invalid or expired verification token.",
                exception.getReason()
        );
    }

    @Test
    void validVerificationTokenCanBeConsumed() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        assertTrue(verified.verified());

        var consumed = consume(
                prepared,
                verified.verificationToken()
        );

        assertNotNull(consumed);

        assertEquals(
                prepared.challengeId(),
                consumed.challengeId()
        );

        assertEquals(
                CustomerOtpChannel.EMAIL,
                consumed.channel()
        );

        assertEquals(
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                consumed.purpose()
        );

        assertEquals(email, consumed.destination());

        assertNull(consumed.customerId());

        assertNotNull(consumed.consumedAt());

        assertEquals(
                consumed.consumedAt(),
                load(prepared.challengeId()).getConsumedAt()
        );

        assertEquals(
                "ConsumedVerification[REDACTED]",
                consumed.toString()
        );
    }

    @Test
    void consumedVerificationTokenCannotBeReplayed() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        consume(prepared, verified.verificationToken());

        Instant originalConsumedAt =
                load(prepared.challengeId()).getConsumedAt();

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );

        assertEquals(
                originalConsumedAt,
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void incorrectVerificationTokenIsRejected() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        String wrongToken =
                securityUtil.generateVerificationToken();

        assertNotEquals(
                verified.verificationToken(),
                wrongToken
        );

        assertTokenRejected(
                () -> consume(prepared, wrongToken)
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );

        assertNotNull(
                consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void malformedVerificationTokensAreRejected() {

        var prepared = prepareDeliveredEmailRegistration();

        verify(prepared, prepared.otp());

        for (String invalid : new String[] {
                null,
                "",
                "123456",
                "invalid-token",
                " ".repeat(43),
                "A".repeat(42),
                "A".repeat(44)
        }) {

            assertTokenRejected(
                    () -> consume(prepared, invalid)
            );
        }

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void unverifiedChallengeCannotBeConsumed() {

        var prepared = prepareDeliveredEmailRegistration();

        assertTokenRejected(
                () -> consume(
                        prepared,
                        securityUtil.generateVerificationToken()
                )
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void expiredVerificationTokenCannotBeConsumed() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        int updated = jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at =
                        created_at - interval '601 seconds',
                    expires_at =
                        expires_at - interval '601 seconds',
                    resend_available_at =
                        resend_available_at - interval '601 seconds',
                    delivered_at =
                        delivered_at - interval '601 seconds',
                    verified_at =
                        verified_at - interval '601 seconds',
                    verification_token_expires_at =
                        verification_token_expires_at
                        - interval '601 seconds'
                WHERE challenge_id = ?
                """,
                prepared.challengeId()
        );

        assertEquals(1, updated);

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void verificationTokenRemainsValidAfterOriginalOtpExpires() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        int updated = jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at =
                        created_at - interval '301 seconds',
                    expires_at =
                        expires_at - interval '301 seconds',
                    resend_available_at =
                        resend_available_at - interval '301 seconds',
                    delivered_at =
                        delivered_at - interval '301 seconds',
                    verified_at =
                        verified_at - interval '301 seconds',
                    verification_token_expires_at =
                        verification_token_expires_at
                        - interval '301 seconds'
                WHERE challenge_id = ?
                """,
                prepared.challengeId()
        );

        assertEquals(1, updated);

        var challenge = load(prepared.challengeId());

        assertTrue(
                challenge.getExpiresAt().isBefore(Instant.now())
        );

        assertTrue(
                challenge.getVerificationTokenExpiresAt()
                        .isAfter(Instant.now())
        );

        assertNotNull(
                consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void invalidatedVerificationTokenCannotBeConsumed() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        UPDATE public.customer_auth_otp_challenges
                        SET invalidated_at = CURRENT_TIMESTAMP
                        WHERE challenge_id = ?
                        """,
                        prepared.challengeId()
                )
        );

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void verificationTokenCannotBeUsedForDifferentPurpose() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        assertTokenRejected(
                () -> newTransaction().execute(status ->

                        service.consumeVerificationToken(
                                prepared.challengeId(),
                                CustomerOtpChannel.EMAIL,
                                CustomerOtpPurpose.EMAIL_LOGIN,
                                email,
                                verified.verificationToken()
                        )
                )
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void verificationTokenCannotBeUsedForDifferentDestination() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        String otherEmail = "other-" + email;

        try {

            assertTokenRejected(
                    () -> newTransaction().execute(status ->

                            service.consumeVerificationToken(
                                    prepared.challengeId(),
                                    prepared.channel(),
                                    prepared.purpose(),
                                    otherEmail,
                                    verified.verificationToken()
                            )
                    )
            );

            assertNull(
                    load(prepared.challengeId()).getConsumedAt()
            );

        } finally {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = 'EMAIL'
                      AND destination = ?
                    """,
                    otherEmail
            );
        }
    }

    @Test
    void tokenConsumptionRequiresExistingTransaction() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        assertThrows(
                org.springframework.transaction
                        .IllegalTransactionStateException.class,

                () -> service.consumeVerificationToken(
                        prepared.challengeId(),
                        prepared.channel(),
                        prepared.purpose(),
                        prepared.destination(),
                        verified.verificationToken()
                )
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void tokenConsumptionRollsBackWhenAccountOperationFails() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        IllegalStateException failure =
                assertThrows(
                        IllegalStateException.class,

                        () -> newTransaction().execute(status -> {

                            service.consumeVerificationToken(
                                    prepared.challengeId(),
                                    prepared.channel(),
                                    prepared.purpose(),
                                    prepared.destination(),
                                    verified.verificationToken()
                            );

                            createCustomer(true, true, false);

                            throw new IllegalStateException(
                                    "Intentional account operation failure"
                            );
                        })
                );

        assertEquals(
                "Intentional account operation failure",
                failure.getMessage()
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );

        assertFalse(
                customerRepository.existsById(customerId)
        );

        assertNotNull(
                consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void mobileRegistrationTokenCanBeConsumed() {

        var prepared = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(prepared, prepared.otp());

        var consumed = consume(
                prepared,
                verified.verificationToken()
        );

        assertEquals(MOBILE, consumed.destination());

        assertNull(consumed.customerId());
    }

    @Test
    void emailLoginTokenIsBoundToCustomer() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(prepared, prepared.otp());

        var consumed = consume(
                prepared,
                verified.verificationToken()
        );

        assertEquals(customerId, consumed.customerId());
    }

    @Test
    void mobileLoginTokenIsBoundToCustomer() {

        createCustomer(true, false, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(prepared, prepared.otp());

        var consumed = consume(
                prepared,
                verified.verificationToken()
        );

        assertEquals(customerId, consumed.customerId());
    }

    @Test
    void passwordResetTokenIsBoundToCustomer() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(prepared, prepared.otp());

        var consumed = consume(
                prepared,
                verified.verificationToken()
        );

        assertEquals(customerId, consumed.customerId());

        assertEquals(
                CustomerOtpPurpose.PASSWORD_RESET,
                consumed.purpose()
        );
    }

    @Test
    void deactivatedCustomerCannotConsumeLoginToken() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(prepared, prepared.otp());

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET active = false
                        WHERE id = ?
                        """,
                        customerId
                )
        );

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );

        assertNull(
                load(prepared.challengeId()).getConsumedAt()
        );
    }

    @Test
    void revokedContactCannotConsumeLoginToken() {

        createCustomer(true, true, false);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(prepared, prepared.otp());

        assertEquals(
                1,
                jdbcTemplate.update(
                        """
                        UPDATE public.customers
                        SET email_verified = false,
                            email_verified_at = NULL
                        WHERE id = ?
                        """,
                        customerId
                )
        );

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void registrationTokenRejectedIfAccountAlreadyExists() {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        createCustomer(true, false, false);

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void concurrentTokenConsumptionAllowsExactlyOneSuccess()
            throws Exception {

        var prepared = prepareDeliveredEmailRegistration();

        var verified = verify(prepared, prepared.otp());

        var executor =
                java.util.concurrent.Executors
                        .newFixedThreadPool(2);

        var firstConsumed =
                new java.util.concurrent.CountDownLatch(1);

        var secondStarted =
                new java.util.concurrent.CountDownLatch(1);

        var releaseFirst =
                new java.util.concurrent.CountDownLatch(1);

        var seconds =
                java.util.concurrent.TimeUnit.SECONDS;

        try {

            var first = executor.submit(() ->

                    newTransaction().execute(status -> {

                        jdbcTemplate.execute(
                                "SET LOCAL lock_timeout = '10s'"
                        );

                        service.consumeVerificationToken(
                                prepared.challengeId(),
                                prepared.channel(),
                                prepared.purpose(),
                                prepared.destination(),
                                verified.verificationToken()
                        );

                        firstConsumed.countDown();

                        try {

                            if (!releaseFirst.await(8, seconds)) {

                                throw new IllegalStateException(
                                        "Timed out waiting for release."
                                );
                            }

                        } catch (InterruptedException exception) {

                            Thread.currentThread().interrupt();

                            throw new IllegalStateException(
                                    "Test interrupted.",
                                    exception
                            );
                        }

                        return true;
                    })
            );

            assertTrue(firstConsumed.await(5, seconds));

            var second = executor.submit(() -> {

                try {

                    newTransaction().execute(status -> {

                        jdbcTemplate.execute(
                                "SET LOCAL lock_timeout = '10s'"
                        );

                        secondStarted.countDown();

                        return service.consumeVerificationToken(
                                prepared.challengeId(),
                                prepared.channel(),
                                prepared.purpose(),
                                prepared.destination(),
                                verified.verificationToken()
                        );
                    });

                    return true;

                } catch (ResponseStatusException exception) {

                    assertEquals(
                            HttpStatus.UNAUTHORIZED,
                            exception.getStatusCode()
                    );

                    return false;
                }
            });

            assertTrue(secondStarted.await(5, seconds));

            releaseFirst.countDown();

            assertTrue(first.get(12, seconds));

            assertFalse(second.get(12, seconds));

            assertNotNull(
                    load(prepared.challengeId()).getConsumedAt()
            );

        } finally {

            releaseFirst.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(20, seconds)
            );
        }
    }



    private void ageDeliveredChallenge(
            UUID challengeId,
            int seconds) {

        int updated = jdbcTemplate.update(
                """
                UPDATE public.customer_auth_otp_challenges
                SET created_at =
                        created_at - (? * interval '1 second'),
                    expires_at =
                        expires_at - (? * interval '1 second'),
                    resend_available_at =
                        resend_available_at - (? * interval '1 second'),
                    delivered_at =
                        delivered_at - (? * interval '1 second'),
                    invalidated_at =
                        invalidated_at - (? * interval '1 second')
                WHERE challenge_id = ?
                  AND delivery_status = 'DELIVERED'
                  AND verified_at IS NULL
                  AND consumed_at IS NULL
                """,
                seconds,
                seconds,
                seconds,
                seconds,
                seconds,
                challengeId
        );

        assertEquals(1, updated);
    }

    private void submitIncorrectAttempts(
            CustomerAuthOtpTransactionService.PreparedOtp prepared,
            int attempts) {

        for (int attempt = 0; attempt < attempts; attempt++) {

            assertRejected(
                    verify(
                            prepared,
                            incorrectOtp(prepared)
                    )
            );
        }

        assertEquals(
                attempts,
                load(prepared.challengeId())
                        .getFailedAttempts()
        );
    }

    private void assertOtpRequestRateLimited(
            Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                exception.getStatusCode()
        );
    }

    @Test
    void replacementOtpCannotBypassCumulativeFailedAttempts() {

        var first = prepareDeliveredEmailRegistration();

        submitIncorrectAttempts(first, 3);

        ageDeliveredChallenge(
                first.challengeId(),
                61
        );

        var replacement =
                prepareDeliveredEmailRegistration();

        assertNotEquals(
                first.challengeId(),
                replacement.challengeId()
        );

        assertNotNull(
                load(first.challengeId())
                        .getInvalidatedAt()
        );

        submitIncorrectAttempts(replacement, 2);

        assertRejected(
                verify(
                        replacement,
                        replacement.otp()
                )
        );

        var challenge =
                load(replacement.challengeId());

        assertEquals(2, challenge.getFailedAttempts());

        assertNull(challenge.getVerifiedAt());

        assertNull(
                challenge.getVerificationTokenHash()
        );
    }

    @Test
    void cumulativeLimitBlocksReplacementOtpRequests() {

        var first = prepareDeliveredEmailRegistration();

        submitIncorrectAttempts(first, 5);

        ageDeliveredChallenge(
                first.challengeId(),
                61
        );

        assertOtpRequestRateLimited(
                () -> service.prepareOtp(
                        CustomerOtpChannel.EMAIL,
                        CustomerOtpPurpose.EMAIL_REGISTRATION,
                        email
                )
        );

        assertEquals(
                5,
                load(first.challengeId())
                        .getFailedAttempts()
        );
    }

    @Test
    void accountWideLimitAppliesAcrossEmailAndMobile() {

        createCustomer(true, true, true);

        var emailOtp = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(emailOtp));

        submitIncorrectAttempts(emailOtp, 3);

        ageDeliveredChallenge(
                emailOtp.challengeId(),
                61
        );

        var mobileOtp = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(mobileOtp));

        submitIncorrectAttempts(mobileOtp, 2);

        assertRejected(
                verify(
                        mobileOtp,
                        mobileOtp.otp()
                )
        );

        assertEquals(
                3,
                load(emailOtp.challengeId())
                        .getFailedAttempts()
        );

        assertEquals(
                2,
                load(mobileOtp.challengeId())
                        .getFailedAttempts()
        );

        assertNull(
                load(mobileOtp.challengeId())
                        .getVerifiedAt()
        );
    }

    @Test
    void emailFailuresBlockNewMobileLoginRequests() {

        createCustomer(true, true, true);

        var emailOtp = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(emailOtp));

        submitIncorrectAttempts(emailOtp, 5);

        ageDeliveredChallenge(
                emailOtp.challengeId(),
                61
        );

        assertOtpRequestRateLimited(
                () -> service.prepareOtp(
                        CustomerOtpChannel.MOBILE,
                        CustomerOtpPurpose.MOBILE_LOGIN,
                        PHONE
                )
        );
    }

    @Test
    void passwordResetCannotBypassLoginFailedAttemptLimit() {

        createCustomer(true, true, true);

        var loginOtp = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(loginOtp));

        submitIncorrectAttempts(loginOtp, 4);

        ageDeliveredChallenge(
                loginOtp.challengeId(),
                61
        );

        var resetOtp = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.PASSWORD_RESET,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(resetOtp));

        submitIncorrectAttempts(resetOtp, 1);

        assertRejected(
                verify(
                        resetOtp,
                        resetOtp.otp()
                )
        );

        assertNull(
                load(resetOtp.challengeId())
                        .getVerificationTokenHash()
        );
    }

    @Test
    void authenticationAllowedBelowCumulativeLimit() {

        var first = prepareDeliveredEmailRegistration();

        submitIncorrectAttempts(first, 3);

        ageDeliveredChallenge(
                first.challengeId(),
                61
        );

        var replacement =
                prepareDeliveredEmailRegistration();

        submitIncorrectAttempts(replacement, 1);

        var verified = verify(
                replacement,
                replacement.otp()
        );

        assertTrue(verified.verified());

        assertNotNull(
                verified.verificationToken()
        );
    }

    @Test
    void authenticationRecoversAfterFailedAttemptWindow() {

        var first = prepareDeliveredEmailRegistration();

        submitIncorrectAttempts(first, 5);

        ageDeliveredChallenge(
                first.challengeId(),
                1201
        );

        var replacement =
                prepareDeliveredEmailRegistration();

        assertTrue(
                verify(
                        replacement,
                        replacement.otp()
                ).verified()
        );
    }

    @Test
    void failedAttemptsDoNotBlockIndependentDestination() {

        var emailOtp = prepareDeliveredEmailRegistration();

        submitIncorrectAttempts(emailOtp, 5);

        var mobileOtp = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_REGISTRATION,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(mobileOtp));

        assertTrue(
                verify(
                        mobileOtp,
                        mobileOtp.otp()
                ).verified()
        );
    }



    @Autowired
    private CustomerAccountSecurityService accountSecurityService;

    private String newEncodedPassword() {

        return new org.springframework.security.crypto.bcrypt
                .BCryptPasswordEncoder(12)
                .encode("Security-Test-Password-2026!");
    }

    @Test
    void accountInvalidationIncrementsTokenVersion() {

        createCustomer(true, true, true);

        long previousVersion = customerRepository
                .findById(customerId)
                .orElseThrow()
                .getTokenVersion();

        newTransaction().executeWithoutResult(status ->
                accountSecurityService
                        .invalidateAuthentication(customerId)
        );

        assertEquals(
                previousVersion + 1,
                customerRepository.findById(customerId)
                        .orElseThrow()
                        .getTokenVersion()
        );
    }

    @Test
    void accountInvalidationRejectsOutstandingOtp() {

        createCustomer(true, true, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        newTransaction().executeWithoutResult(status ->
                accountSecurityService
                        .invalidateAuthentication(customerId)
        );

        assertNotNull(
                load(prepared.challengeId())
                        .getInvalidatedAt()
        );

        assertRejected(
                verify(prepared, prepared.otp())
        );
    }

    @Test
    void accountInvalidationRejectsVerifiedToken() {

        createCustomer(true, true, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(
                prepared,
                prepared.otp()
        );

        assertTrue(verified.verified());

        newTransaction().executeWithoutResult(status ->
                accountSecurityService
                        .invalidateAuthentication(customerId)
        );

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void accountInvalidationAppliesAcrossBothChannels() {

        createCustomer(true, true, true);

        var emailOtp = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(emailOtp));

        ageDeliveredChallenge(
                emailOtp.challengeId(),
                61
        );

        var mobileOtp = service.prepareOtp(
                CustomerOtpChannel.MOBILE,
                CustomerOtpPurpose.MOBILE_LOGIN,
                PHONE
        ).orElseThrow();

        assertTrue(markDelivered(mobileOtp));

        newTransaction().executeWithoutResult(status ->
                accountSecurityService
                        .invalidateAuthentication(customerId)
        );

        assertNotNull(
                load(emailOtp.challengeId())
                        .getInvalidatedAt()
        );

        assertNotNull(
                load(mobileOtp.challengeId())
                        .getInvalidatedAt()
        );

        assertRejected(
                verify(emailOtp, emailOtp.otp())
        );

        assertRejected(
                verify(mobileOtp, mobileOtp.otp())
        );
    }

    @Test
    void passwordChangeUpdatesAccountSecurityState() {

        createCustomer(true, true, true);

        long previousVersion = customerRepository
                .findById(customerId)
                .orElseThrow()
                .getTokenVersion();

        String encodedPassword = newEncodedPassword();

        newTransaction().executeWithoutResult(status ->
                accountSecurityService.recordPasswordChange(
                        customerId,
                        encodedPassword
                )
        );

        var customer = customerRepository
                .findById(customerId)
                .orElseThrow();

        assertEquals(
                encodedPassword,
                customer.getPassword()
        );

        assertNotNull(
                customer.getPasswordChangedAt()
        );

        assertEquals(
                previousVersion + 1,
                customer.getTokenVersion()
        );
    }

    @Test
    void passwordChangeInvalidatesOutstandingResetToken() {

        createCustomer(true, true, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.PASSWORD_RESET,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(
                prepared,
                prepared.otp()
        );

        assertTrue(verified.verified());

        String encodedPassword = newEncodedPassword();

        newTransaction().executeWithoutResult(status ->
                accountSecurityService.recordPasswordChange(
                        customerId,
                        encodedPassword
                )
        );

        assertNotNull(
                load(prepared.challengeId())
                        .getInvalidatedAt()
        );

        assertTokenRejected(
                () -> consume(
                        prepared,
                        verified.verificationToken()
                )
        );
    }

    @Test
    void passwordChangeAndInvalidationRollBackTogether() {

        createCustomer(true, true, true);

        var original = customerRepository
                .findById(customerId)
                .orElseThrow();

        String originalPassword = original.getPassword();

        long originalVersion = original.getTokenVersion();

        var originalChangedAt =
                original.getPasswordChangedAt();

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        String encodedPassword = newEncodedPassword();

        assertThrows(
                IllegalStateException.class,
                () -> newTransaction().executeWithoutResult(
                        status -> {

                            accountSecurityService
                                    .recordPasswordChange(
                                            customerId,
                                            encodedPassword
                                    );

                            throw new IllegalStateException(
                                    "Intentional rollback"
                            );
                        }
                )
        );

        var restored = customerRepository
                .findById(customerId)
                .orElseThrow();

        assertEquals(
                originalPassword,
                restored.getPassword()
        );

        assertEquals(
                originalVersion,
                restored.getTokenVersion()
        );

        assertEquals(
                originalChangedAt,
                restored.getPasswordChangedAt()
        );

        assertNull(
                load(prepared.challengeId())
                        .getInvalidatedAt()
        );

        assertTrue(
                verify(
                        prepared,
                        prepared.otp()
                ).verified()
        );
    }

    @Test
    void invalidationPreservesConsumedTokenHistory() {

        createCustomer(true, true, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        var verified = verify(
                prepared,
                prepared.otp()
        );

        assertTrue(verified.verified());

        consume(
                prepared,
                verified.verificationToken()
        );

        var consumedAt = load(prepared.challengeId())
                .getConsumedAt();

        assertNotNull(consumedAt);

        newTransaction().executeWithoutResult(status ->
                accountSecurityService
                        .invalidateAuthentication(customerId)
        );

        var challenge = load(prepared.challengeId());

        assertEquals(
                consumedAt,
                challenge.getConsumedAt()
        );

        assertNull(challenge.getInvalidatedAt());
    }

    @Test
    void invalidationPreservesFailedAttemptHistory() {

        createCustomer(true, true, true);

        var prepared = service.prepareOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        ).orElseThrow();

        assertTrue(markDelivered(prepared));

        submitIncorrectAttempts(prepared, 3);

        newTransaction().executeWithoutResult(status ->
                accountSecurityService
                        .invalidateAuthentication(customerId)
        );

        var challenge = load(prepared.challengeId());

        assertEquals(3, challenge.getFailedAttempts());

        assertNotNull(challenge.getInvalidatedAt());
    }

    @Test
    void plaintextPasswordCannotBeStoredBySecurityService() {

        createCustomer(true, true, true);

        assertThrows(
                IllegalArgumentException.class,
                () -> newTransaction().executeWithoutResult(
                        status ->
                                accountSecurityService
                                        .recordPasswordChange(
                                                customerId,
                                                "PlaintextPassword123!"
                                        )
                )
        );
    }

    @Test
    void inactiveCustomerCannotChangePassword() {

        createCustomer(false, true, true);

        String encodedPassword = newEncodedPassword();

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> newTransaction()
                                .executeWithoutResult(status ->
                                        accountSecurityService
                                                .recordPasswordChange(
                                                        customerId,
                                                        encodedPassword
                                                )
                                )
                );

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode()
        );
    }

    @Test
    void accountInvalidationRequiresExistingTransaction() {

        assertThrows(
                org.springframework.transaction
                        .IllegalTransactionStateException.class,
                () -> accountSecurityService
                        .invalidateAuthentication(customerId)
        );
    }

}