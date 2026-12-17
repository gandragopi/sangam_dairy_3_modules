package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.service.CustomerAuthOtpLockService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class CustomerAuthOtpConcurrencyIntegrationTest {

    @Autowired
    private CustomerAuthOtpLockService lockService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate newTransaction() {

        TransactionTemplate template =
                new TransactionTemplate(transactionManager);

        template.setTimeout(15);

        return template;
    }

    private void configureDatabaseTimeouts() {

        jdbcTemplate.execute(
                "SET LOCAL lock_timeout = '10s'"
        );

        jdbcTemplate.execute(
                "SET LOCAL statement_timeout = '12s'"
        );
    }

    private void awaitLatch(CountDownLatch latch) {

        try {

            if (!latch.await(10, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrency test latch timed out."
                );
            }

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Concurrency test interrupted.",
                    exception
            );
        }
    }

    private void verifySameDestinationSerialization(
            CustomerOtpChannel channel,
            String firstInput,
            String secondInput,
            String normalizedDestination) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch firstLockAcquired =
                new CountDownLatch(1);

        CountDownLatch secondRequestStarted =
                new CountDownLatch(1);

        CountDownLatch releaseFirstLock =
                new CountDownLatch(1);

        try {

            Future<String> first = executor.submit(
                    () -> newTransaction().execute(status -> {

                        configureDatabaseTimeouts();

                        String destination =
                                lockService.lockDestination(
                                        channel,
                                        firstInput
                                );

                        firstLockAcquired.countDown();

                        awaitLatch(releaseFirstLock);

                        return destination;
                    })
            );

            assertTrue(
                    firstLockAcquired.await(
                            5,
                            TimeUnit.SECONDS
                    )
            );

            Future<String> second = executor.submit(
                    () -> newTransaction().execute(status -> {

                        configureDatabaseTimeouts();

                        secondRequestStarted.countDown();

                        return lockService.lockDestination(
                                channel,
                                secondInput
                        );
                    })
            );

            assertTrue(
                    secondRequestStarted.await(
                            5,
                            TimeUnit.SECONDS
                    )
            );

            assertThrows(
                    TimeoutException.class,
                    () -> second.get(
                            500,
                            TimeUnit.MILLISECONDS
                    )
            );

            releaseFirstLock.countDown();

            assertEquals(
                    normalizedDestination,
                    first.get(5, TimeUnit.SECONDS)
            );

            assertEquals(
                    normalizedDestination,
                    second.get(5, TimeUnit.SECONDS)
            );

            Long count = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.customer_auth_otp_locks
                    WHERE channel = ?
                      AND destination = ?
                    """,
                    Long.class,
                    channel.name(),
                    normalizedDestination
            );

            assertEquals(Long.valueOf(1L), count);

        } finally {

            releaseFirstLock.countDown();

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    20,
                    TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrency test workers did not terminate."
                );
            }

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = ?
                      AND destination = ?
                    """,
                    channel.name(),
                    normalizedDestination
            );
        }
    }

    @Test
    void concurrentEmailRequestsAreSerialized()
            throws Exception {

        String destination =
                "concurrency-" + UUID.randomUUID()
                        + "@example.test";

        verifySameDestinationSerialization(
                CustomerOtpChannel.EMAIL,
                destination,
                " " + destination.toUpperCase(
                        java.util.Locale.ROOT
                ) + " ",
                destination
        );
    }

    @Test
    void concurrentMobileRequestsAreSerialized()
            throws Exception {

        verifySameDestinationSerialization(
                CustomerOtpChannel.MOBILE,
                "9000000071",
                "+919000000071",
                "+919000000071"
        );
    }

    @Test
    void differentDestinationsCanBeLockedIndependently()
            throws Exception {

        String firstDestination =
                "first-" + UUID.randomUUID()
                        + "@example.test";

        String secondDestination =
                "second-" + UUID.randomUUID()
                        + "@example.test";

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch firstLockAcquired =
                new CountDownLatch(1);

        CountDownLatch releaseFirstLock =
                new CountDownLatch(1);

        try {

            Future<String> first = executor.submit(
                    () -> newTransaction().execute(status -> {

                        configureDatabaseTimeouts();

                        String destination =
                                lockService.lockDestination(
                                        CustomerOtpChannel.EMAIL,
                                        firstDestination
                                );

                        firstLockAcquired.countDown();

                        awaitLatch(releaseFirstLock);

                        return destination;
                    })
            );

            assertTrue(
                    firstLockAcquired.await(
                            5,
                            TimeUnit.SECONDS
                    )
            );

            Future<String> second = executor.submit(
                    () -> newTransaction().execute(status -> {

                        configureDatabaseTimeouts();

                        return lockService.lockDestination(
                                CustomerOtpChannel.EMAIL,
                                secondDestination
                        );
                    })
            );

            assertEquals(
                    secondDestination,
                    second.get(5, TimeUnit.SECONDS)
            );

            assertFalse(first.isDone());

            releaseFirstLock.countDown();

            assertEquals(
                    firstDestination,
                    first.get(5, TimeUnit.SECONDS)
            );

        } finally {

            releaseFirstLock.countDown();

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    20,
                    TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrency test workers did not terminate."
                );
            }

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = 'EMAIL'
                      AND destination IN (?, ?)
                    """,
                    firstDestination,
                    secondDestination
            );
        }
    }

    @Test
    void destinationLockRequiresActiveTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> lockService.lockDestination(
                        CustomerOtpChannel.EMAIL,
                        "no-transaction@example.test"
                )
        );
    }

    @Test
    void destinationLockIsReleasedAfterRollback() {

        String destination =
                "rollback-" + UUID.randomUUID()
                        + "@example.test";

        try {

            newTransaction().executeWithoutResult(status -> {

                configureDatabaseTimeouts();

                assertEquals(
                        destination,
                        lockService.lockDestination(
                                CustomerOtpChannel.EMAIL,
                                destination
                        )
                );

                status.setRollbackOnly();
            });

            Long countAfterRollback =
                    jdbcTemplate.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM public.customer_auth_otp_locks
                            WHERE channel = 'EMAIL'
                              AND destination = ?
                            """,
                            Long.class,
                            destination
                    );

            assertEquals(
                    Long.valueOf(0L),
                    countAfterRollback
            );

            String acquired =
                    newTransaction().execute(status -> {

                        configureDatabaseTimeouts();

                        return lockService.lockDestination(
                                CustomerOtpChannel.EMAIL,
                                destination
                        );
                    });

            assertEquals(destination, acquired);

        } finally {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.customer_auth_otp_locks
                    WHERE channel = 'EMAIL'
                      AND destination = ?
                    """,
                    destination
            );
        }
    }
}