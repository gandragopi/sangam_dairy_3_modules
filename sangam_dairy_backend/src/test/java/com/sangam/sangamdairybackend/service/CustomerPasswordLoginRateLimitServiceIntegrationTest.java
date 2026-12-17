package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.CustomerPasswordLoginAttempt;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.CustomerPasswordLoginAttemptRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;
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
class CustomerPasswordLoginRateLimitServiceIntegrationTest {

    private static final String PHONE = "9000000097";

    @Autowired
    private CustomerPasswordLoginRateLimitService rateLimitService;

    @Autowired
    private CustomerPasswordLoginAttemptRepository attemptRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private CustomerPasswordSecurityService passwordSecurityService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String customerId;

    private String email;

    private TransactionTemplate transaction;

    @BeforeEach
    void setUp() {

        transaction = new TransactionTemplate(
                transactionManager
        );

        transaction.setTimeout(15);

        assertFalse(
                customerRepository.existsByPhone(PHONE),
                "Test phone number is already in use."
        );

        email = "rate-limit-" + UUID.randomUUID()
                + "@example.test";

        Customer customer = new Customer();

        customer.setName("Rate Limit Test Customer");
        customer.setEmail(email);
        customer.setPhone(PHONE);
        customer.setActive(true);

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        "SecureRateLimitTest@2026"
                )
        );

        customer.setEmailVerified(true);
        customer.setEmailVerifiedAt(Instant.now());

        customer.setMobileVerified(true);
        customer.setMobileVerifiedAt(Instant.now());

        customer.setTokenVersion(0L);

        Customer saved = customerRepository.saveAndFlush(
                customer
        );

        customerId = saved.getId();

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @AfterEach
    void cleanUp() {

        if (customerId != null && email != null) {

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

    private void failOnce() {

        transaction.executeWithoutResult(status ->
                rateLimitService.recordFailure(customerId)
        );
    }

    private void failTimes(int count) {

        for (int i = 0; i < count; i++) {

            failOnce();
        }
    }

    private boolean isLocked() {

        return Boolean.TRUE.equals(
                transaction.execute(status ->
                        rateLimitService.isLocked(customerId)
                )
        );
    }

    private CustomerPasswordLoginAttempt attempt() {

        return attemptRepository
                .findById(customerId)
                .orElseThrow();
    }

    private void reset() {

        transaction.executeWithoutResult(status ->
                rateLimitService.resetFailures(customerId)
        );
    }

    private void ageAttemptBySixteenMinutes() {

        int updated = jdbcTemplate.update(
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

        assertEquals(1, updated);
    }

    @Test
    void newAccountIsNotLocked() {

        assertFalse(isLocked());

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void firstFailureCreatesAttemptRecord() {

        failOnce();

        CustomerPasswordLoginAttempt saved = attempt();

        assertEquals(1, saved.getFailedAttempts());
        assertNotNull(saved.getWindowStartedAt());
        assertNotNull(saved.getLastFailedAt());
        assertNull(saved.getLockedUntil());

        assertFalse(isLocked());
    }

    @Test
    void fourFailuresDoNotLockAccount() {

        failTimes(4);

        assertEquals(4, attempt().getFailedAttempts());

        assertFalse(isLocked());
    }

    @Test
    void fifthFailureLocksAccount() {

        failTimes(5);

        CustomerPasswordLoginAttempt saved = attempt();

        assertEquals(5, saved.getFailedAttempts());

        assertTrue(isLocked());

        assertEquals(
                saved.getLastFailedAt().plusSeconds(900),
                saved.getLockedUntil()
        );
    }

    @Test
    void additionalFailuresDoNotExtendLockout() {

        failTimes(5);

        CustomerPasswordLoginAttempt before = attempt();

        failTimes(3);

        CustomerPasswordLoginAttempt after = attempt();

        assertEquals(5, after.getFailedAttempts());

        assertEquals(
                before.getLockedUntil(),
                after.getLockedUntil()
        );

        assertEquals(
                before.getLastFailedAt(),
                after.getLastFailedAt()
        );

        assertEquals(
                before.getUpdatedAt(),
                after.getUpdatedAt()
        );
    }

    @Test
    void resetClearsFailureState() {

        failTimes(4);

        reset();

        CustomerPasswordLoginAttempt saved = attempt();

        assertEquals(0, saved.getFailedAttempts());

        assertNull(saved.getWindowStartedAt());
        assertNull(saved.getLastFailedAt());
        assertNull(saved.getLockedUntil());

        assertFalse(isLocked());
    }

    @Test
    void resetWithoutExistingRecordDoesNotCreateRecord() {

        reset();

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void expiredFailureWindowStartsNewCounter() {

        failTimes(4);

        ageAttemptBySixteenMinutes();

        failOnce();

        assertEquals(1, attempt().getFailedAttempts());

        assertFalse(isLocked());
    }

    @Test
    void expiredLockoutAllowsNewFailureWindow() {

        failTimes(5);

        assertTrue(isLocked());

        ageAttemptBySixteenMinutes();

        assertFalse(isLocked());

        failOnce();

        CustomerPasswordLoginAttempt saved = attempt();

        assertEquals(1, saved.getFailedAttempts());

        assertNull(saved.getLockedUntil());
    }

    @Test
    void rolledBackFailureDoesNotPersist() {

        transaction.executeWithoutResult(status -> {

            rateLimitService.recordFailure(customerId);

            status.setRollbackOnly();
        });

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void rolledBackResetPreservesPreviousFailures() {

        failTimes(3);

        transaction.executeWithoutResult(status -> {

            rateLimitService.resetFailures(customerId);

            status.setRollbackOnly();
        });

        assertEquals(3, attempt().getFailedAttempts());
    }

    @Test
    void lockCheckRequiresTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> rateLimitService.isLocked(customerId)
        );
    }

    @Test
    void failureRecordingRequiresTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> rateLimitService.recordFailure(customerId)
        );
    }

    @Test
    void resetRequiresTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> rateLimitService.resetFailures(customerId)
        );
    }

    @Test
    void deletingCustomerCascadesToAttemptRecord() {

        failOnce();

        assertTrue(
                attemptRepository.existsById(customerId)
        );

        int deleted = jdbcTemplate.update(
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

        assertEquals(1, deleted);

        assertFalse(
                attemptRepository.existsById(customerId)
        );
    }

    @Test
    void concurrentFailuresCannotBypassAttemptLimit()
            throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(6);

        CountDownLatch ready = new CountDownLatch(6);

        CountDownLatch start = new CountDownLatch(1);

        List<Future<?>> futures = new ArrayList<>();

        try {

            for (int i = 0; i < 6; i++) {

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(10, TimeUnit.SECONDS)) {

                        throw new IllegalStateException(
                                "Concurrent test start timed out."
                        );
                    }

                    TransactionTemplate workerTransaction =
                            new TransactionTemplate(
                                    transactionManager
                            );

                    workerTransaction.setTimeout(15);

                    workerTransaction.executeWithoutResult(
                            status -> {

                                jdbcTemplate.execute(
                                        "SET LOCAL lock_timeout = '10s'"
                                );

                                jdbcTemplate.execute(
                                        "SET LOCAL statement_timeout = '12s'"
                                );

                                rateLimitService.recordFailure(
                                        customerId
                                );
                            }
                    );

                    return null;
                }));
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS)
            );

            start.countDown();

            for (Future<?> future : futures) {

                future.get(20, TimeUnit.SECONDS);
            }

            assertEquals(
                    5,
                    attempt().getFailedAttempts()
            );

            assertTrue(isLocked());

            Integer records = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.customer_password_login_attempts
                    WHERE customer_id = ?
                    """,
                    Integer.class,
                    customerId
            );

            assertEquals(1, records);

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
}
