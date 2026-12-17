package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;
import com.sangam.sangamdairybackend.repository.CustomerAuthOtpChallengeRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerAuthOtpServiceIntegrationTest {

    @Autowired
    private CustomerAuthOtpService service;

    @Autowired
    private CustomerAuthOtpChallengeRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private CustomerAuthOtpDeliveryService deliveryService;

    private String email;

    private final AtomicReference<String> capturedOtp =
            new AtomicReference<>();

    @BeforeEach
    void setUp() {

        email = "orchestration-" + UUID.randomUUID()
                + "@example.test";

        capturedOtp.set(null);
    }

    @AfterEach
    void cleanUp() {

        if (email == null) {
            return;
        }

        jdbcTemplate.update("""
                DELETE FROM public.customer_auth_otp_challenges
                WHERE channel = 'EMAIL'
                  AND destination = ?
                """, email);

        jdbcTemplate.update("""
                DELETE FROM public.customer_auth_otp_locks
                WHERE channel = 'EMAIL'
                  AND destination = ?
                """, email);

        capturedOtp.set(null);
    }

    private void captureSuccessfulDelivery() {

        doAnswer(invocation -> {

            assertFalse(
                    TransactionSynchronizationManager
                            .isActualTransactionActive()
            );

            String otp = invocation.getArgument(3);

            assertNotNull(otp);

            assertTrue(otp.matches("[0-9]{6}"));

            capturedOtp.set(otp);

            Integer pendingCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.customer_auth_otp_challenges
                    WHERE channel = 'EMAIL'
                      AND destination = ?
                      AND delivery_status = 'PENDING'
                      AND invalidated_at IS NULL
                    """,
                    Integer.class,
                    email
            );

            assertEquals(1, pendingCount);

            return null;

        }).when(deliveryService).deliverOtp(
                eq(CustomerOtpChannel.EMAIL),
                eq(CustomerOtpPurpose.EMAIL_REGISTRATION),
                eq(email),
                anyString()
        );
    }

    private CustomerAuthOtpService.OtpRequestResult
    requestRegistrationOtp() {

        return service.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                email
        );
    }

    private CustomerAuthOtpTransactionService.VerificationResult
    verifyRegistrationOtp(
            UUID challengeId,
            String otp) {

        return service.verifyOtp(
                challengeId,
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_REGISTRATION,
                email,
                otp
        );
    }

    private TransactionTemplate newTransaction() {

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(15);

        return transaction;
    }

    private int challengeCount() {

        return jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.customer_auth_otp_challenges
                WHERE channel = 'EMAIL'
                  AND destination = ?
                """,
                Integer.class,
                email
        );
    }

    private void assertUnauthorized(Runnable operation) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode()
        );
    }

    @Test
    void challengeCommitsBeforeExternalDelivery() {

        captureSuccessfulDelivery();

        var result = requestRegistrationOtp();

        assertTrue(result.accepted());

        assertNotNull(capturedOtp.get());

        var challenge = repository
                .findById(result.challengeId())
                .orElseThrow();

        assertEquals(
                "DELIVERED",
                challenge.getDeliveryStatus().name()
        );

        assertNotNull(challenge.getDeliveredAt());

        assertNull(challenge.getInvalidatedAt());

        assertNotEquals(
                capturedOtp.get(),
                challenge.getOtpHash()
        );

        assertEquals(1, challengeCount());
    }

    @Test
    void successfulOtpVerificationPersistsTokenState() {

        captureSuccessfulDelivery();

        var requested = requestRegistrationOtp();

        var verified = verifyRegistrationOtp(
                requested.challengeId(),
                capturedOtp.get()
        );

        assertTrue(verified.verified());

        assertNotNull(verified.verificationToken());

        var challenge = repository
                .findById(requested.challengeId())
                .orElseThrow();

        assertNotNull(challenge.getVerifiedAt());

        assertNotNull(
                challenge.getVerificationTokenHash()
        );

        assertNotEquals(
                verified.verificationToken(),
                challenge.getVerificationTokenHash()
        );

        assertNull(challenge.getConsumedAt());
    }

    @Test
    void incorrectOtpAttemptCommitsBeforeUnauthorizedResponse() {

        captureSuccessfulDelivery();

        var requested = requestRegistrationOtp();

        String incorrect =
                "000000".equals(capturedOtp.get())
                        ? "111111"
                        : "000000";

        assertUnauthorized(
                () -> verifyRegistrationOtp(
                        requested.challengeId(),
                        incorrect
                )
        );

        var challenge = repository
                .findById(requested.challengeId())
                .orElseThrow();

        assertEquals(1, challenge.getFailedAttempts());

        assertNull(challenge.getVerifiedAt());
    }

    @Test
    void verifiedOtpCannotBeReplayed() {

        captureSuccessfulDelivery();

        var requested = requestRegistrationOtp();

        assertTrue(
                verifyRegistrationOtp(
                        requested.challengeId(),
                        capturedOtp.get()
                ).verified()
        );

        assertUnauthorized(
                () -> verifyRegistrationOtp(
                        requested.challengeId(),
                        capturedOtp.get()
                )
        );
    }

    @Test
    void failedDeliveryPersistsInvalidatedChallenge() {

        doThrow(new IllegalStateException(
                "Simulated provider failure"
        )).when(deliveryService).deliverOtp(
                eq(CustomerOtpChannel.EMAIL),
                eq(CustomerOtpPurpose.EMAIL_REGISTRATION),
                eq(email),
                anyString()
        );

        var result = requestRegistrationOtp();

        assertTrue(result.accepted());

        assertTrue(
                repository.findById(
                        result.challengeId()
                ).isEmpty()
        );

        Integer failedCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.customer_auth_otp_challenges
                WHERE channel = 'EMAIL'
                  AND destination = ?
                  AND delivery_status = 'FAILED'
                  AND invalidated_at IS NOT NULL
                  AND delivered_at IS NULL
                """,
                Integer.class,
                email
        );

        assertEquals(1, failedCount);

        assertEquals(1, challengeCount());
    }

    @Test
    void unavailableProviderCreatesNoChallenge() {

        doThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE
        )).when(deliveryService)
                .requireAvailable(CustomerOtpChannel.EMAIL);

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        this::requestRegistrationOtp
                );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        assertEquals(0, challengeCount());

        verify(deliveryService, never()).deliverOtp(
                any(), any(), anyString(), anyString()
        );
    }

    @Test
    void unknownAccountDoesNotReceiveLoginOtp() {

        var result = service.requestOtp(
                CustomerOtpChannel.EMAIL,
                CustomerOtpPurpose.EMAIL_LOGIN,
                email
        );

        assertTrue(result.accepted());

        assertNotNull(result.challengeId());

        assertEquals(0, challengeCount());

        verify(deliveryService, never()).deliverOtp(
                any(), any(), anyString(), anyString()
        );
    }

    @Test
    void rateLimitedRequestDoesNotSendSecondOtp() {

        captureSuccessfulDelivery();

        var first = requestRegistrationOtp();

        var second = requestRegistrationOtp();

        assertTrue(first.accepted());

        assertTrue(second.accepted());

        assertNotEquals(
                first.challengeId(),
                second.challengeId()
        );

        assertEquals(
                first.message(),
                second.message()
        );

        assertEquals(1, challengeCount());

        verify(deliveryService, times(1)).deliverOtp(
                eq(CustomerOtpChannel.EMAIL),
                eq(CustomerOtpPurpose.EMAIL_REGISTRATION),
                eq(email),
                anyString()
        );
    }

    @Test
    void requestOtpRejectsExistingTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> newTransaction().executeWithoutResult(
                        status -> requestRegistrationOtp()
                )
        );

        assertEquals(0, challengeCount());

        verifyNoInteractions(deliveryService);
    }

    @Test
    void verifyOtpRejectsExistingTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> newTransaction().executeWithoutResult(
                        status -> verifyRegistrationOtp(
                                UUID.randomUUID(),
                                "123456"
                        )
                )
        );

        assertEquals(0, challengeCount());

        verifyNoInteractions(deliveryService);
    }
}