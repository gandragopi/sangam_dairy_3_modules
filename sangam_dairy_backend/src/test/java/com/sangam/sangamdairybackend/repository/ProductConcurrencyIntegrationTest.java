package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.service.ProductWriteService;
import com.sangam.sangamdairybackend.util.ProductIdentity;
import com.sangam.sangamdairybackend.util.ProductDatabaseConflict;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test",
        "spring.datasource.username=sangam_dairy_customer_security_test_user",
        "spring.datasource.password=${CUSTOMER_SECURITY_TEST_DB_PASSWORD}",
        "spring.flyway.enabled=true",
        "spring.flyway.clean-disabled=true",
        "spring.flyway.validate-on-migrate=true",
        "spring.flyway.baseline-on-migrate=false",
        "spring.flyway.out-of-order=false",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=never",
        "app.seed.products.enabled=false",
        "app.mail.enabled=false",
        "app.sms.enabled=false"
})
class ProductConcurrencyIntegrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductWriteService productWriteService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private enum Outcome {
        CREATED,
        DUPLICATE
    }

    @Test
    void concurrentIdenticalProductsAllowOnlyOneInsert()
            throws Exception {

        String name = "Product Concurrency " + UUID.randomUUID();

        verifyConcurrentCreation(
                name,
                name,
                "500 ML",
                "500 ML");
    }

    @Test
    void concurrentNormalizedProductsAllowOnlyOneInsert()
            throws Exception {

        String name = "Product Concurrency " + UUID.randomUUID();

        verifyConcurrentCreation(
                name,
                "\t" + name.toUpperCase(Locale.ROOT) + "\n",
                "500 ML",
                " 500 ml ");
    }

    @Test
    void concurrentNullAndBlankPackSizesAllowOnlyOneInsert()
            throws Exception {

        String name = "Product Concurrency " + UUID.randomUUID();

        verifyConcurrentCreation(
                name,
                name,
                null,
                " \t ");
    }

    private void verifyConcurrentCreation(
            String firstName,
            String secondName,
            String firstPack,
            String secondPack) throws Exception {

        String category = "Concurrency " + UUID.randomUUID();

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<Outcome> first = executor.submit(
                    () -> attemptCreation(
                            firstName,
                            category,
                            firstPack,
                            barrier));

            Future<Outcome> second = executor.submit(
                    () -> attemptCreation(
                            secondName,
                            category,
                            secondPack,
                            barrier));

            Outcome firstResult =
                    first.get(30, TimeUnit.SECONDS);

            Outcome secondResult =
                    second.get(30, TimeUnit.SECONDS);

            assertNotEquals(firstResult, secondResult);

            assertTrue(
                    firstResult == Outcome.CREATED
                    || secondResult == Outcome.CREATED);

            assertTrue(
                    firstResult == Outcome.DUPLICATE
                    || secondResult == Outcome.DUPLICATE);

            Long persistedCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.products
                    WHERE category = ?
                    """,
                    Long.class,
                    category);

            assertEquals(1L, persistedCount.longValue());

            assertTrue(
                    productRepository.existsByNormalizedIdentity(
                            firstName,
                            category,
                            firstPack));

        } finally {

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    30, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrent test workers did not terminate.");
            }

            jdbcTemplate.update(
                    """
                    DELETE FROM public.products
                    WHERE category = ?
                    """,
                    category);

            Long remaining = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.products
                    WHERE category = ?
                    """,
                    Long.class,
                    category);

            assertEquals(0L, remaining.longValue());
        }
    }

    private Outcome attemptCreation(
            String name,
            String category,
            String packSize,
            CyclicBarrier barrier) {

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(20);

        try {

            transaction.executeWithoutResult(status -> {

                jdbcTemplate.execute(
                        "SET LOCAL lock_timeout = '10s'");

                jdbcTemplate.execute(
                        "SET LOCAL statement_timeout = '15s'");

                assertFalse(
                        productRepository.existsByNormalizedIdentity(
                                name,
                                category,
                                packSize));

                awaitBothTransactions(barrier);

                Product product = new Product();

                product.setName(name);
                product.setCategory(category);
                product.setPackSize(packSize);
                product.setPrice(35.0);
                product.setStockQuantity(100);
                product.setActive(true);

                productRepository.saveAndFlush(product);
            });

            return Outcome.CREATED;

        } catch (DataIntegrityViolationException exception) {

            if (ProductDatabaseConflict.isDuplicateIdentity(
                    exception)) {

                return Outcome.DUPLICATE;
            }

            throw exception;
        }
    }

    @Test
    void concurrentIdenticalUpdatesAllowOnlyOneUpdate()
            throws Exception {

        verifyConcurrentUpdate(
                "Milk C",
                "Milk C",
                "500 ML",
                "500 ML");
    }

    @Test
    void concurrentNormalizedUpdatesAllowOnlyOneUpdate()
            throws Exception {

        verifyConcurrentUpdate(
                "Milk C",
                "\t MILK C \n",
                "500 ML",
                " 500 ml ");
    }

    @Test
    void concurrentNullAndBlankPackUpdatesAllowOnlyOneUpdate()
            throws Exception {

        verifyConcurrentUpdate(
                "Milk C",
                "milk c",
                null,
                " \t ");
    }

    private void verifyConcurrentUpdate(
            String firstName,
            String secondName,
            String firstPack,
            String secondPack) throws Exception {

        String category =
                "Update Concurrency " + UUID.randomUUID();

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Product first = createUpdateFixture(
                    "Milk A", category, 35.0, 10);

            Product second = createUpdateFixture(
                    "Milk B", category, 40.0, 20);

            Long firstId = first.getId();

            Long secondId = second.getId();

            Future<Boolean> firstResult = executor.submit(
                    () -> attemptConcurrentUpdate(
                            firstId,
                            firstName,
                            category,
                            firstPack,
                            55.0,
                            30,
                            barrier));

            Future<Boolean> secondResult = executor.submit(
                    () -> attemptConcurrentUpdate(
                            secondId,
                            secondName,
                            category,
                            secondPack,
                            65.0,
                            40,
                            barrier));

            boolean firstUpdated =
                    firstResult.get(30, TimeUnit.SECONDS);

            boolean secondUpdated =
                    secondResult.get(30, TimeUnit.SECONDS);

            assertNotEquals(
                    firstUpdated,
                    secondUpdated,
                    "Exactly one transaction must succeed.");

            Product persistedFirst =
                    productRepository.findById(firstId)
                            .orElseThrow();

            Product persistedSecond =
                    productRepository.findById(secondId)
                            .orElseThrow();

            if (firstUpdated) {

                assertUpdateState(
                        persistedFirst,
                        ProductIdentity.normalizeName(firstName),
                        ProductIdentity.normalizePackSize(firstPack),
                        55.0,
                        30);

                assertUpdateState(
                        persistedSecond,
                        "Milk B",
                        "1 L",
                        40.0,
                        20);

            } else {

                assertUpdateState(
                        persistedFirst,
                        "Milk A",
                        "1 L",
                        35.0,
                        10);

                assertUpdateState(
                        persistedSecond,
                        ProductIdentity.normalizeName(secondName),
                        ProductIdentity.normalizePackSize(secondPack),
                        65.0,
                        40);
            }

            Long persistedCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.products
                    WHERE category = ?
                    """,
                    Long.class,
                    category);

            assertEquals(2L, persistedCount.longValue());

            assertTrue(
                    productRepository.existsByNormalizedIdentity(
                            firstName,
                            category,
                            firstPack));

        } finally {

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    30, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrent update workers did not terminate.");
            }

            jdbcTemplate.update(
                    "DELETE FROM public.products WHERE category = ?",
                    category);

            Long remaining = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM public.products WHERE category = ?",
                    Long.class,
                    category);

            assertEquals(0L, remaining.longValue());
        }
    }

    private Product createUpdateFixture(
            String name,
            String category,
            double price,
            int stock) {

        Product product = new Product();

        product.setName(name);
        product.setCategory(category);
        product.setPackSize("1 L");
        product.setPrice(price);
        product.setStockQuantity(stock);
        product.setActive(true);

        return productRepository.saveAndFlush(product);
    }

    private boolean attemptConcurrentUpdate(
            Long productId,
            String name,
            String category,
            String packSize,
            double price,
            int stock,
            CyclicBarrier barrier) {

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(20);

        try {

            transaction.executeWithoutResult(status -> {

                jdbcTemplate.execute(
                        "SET LOCAL lock_timeout = '10s'");

                jdbcTemplate.execute(
                        "SET LOCAL statement_timeout = '15s'");

                assertTrue(
                        productRepository.existsById(productId));

                assertFalse(
                        productRepository
                                .existsByNormalizedIdentityExcludingId(
                                        name,
                                        category,
                                        packSize,
                                        productId));

                awaitBothTransactions(barrier);

                Product details = new Product();

                details.setName(name);
                details.setCategory(category);
                details.setPackSize(packSize);
                details.setPrice(price);
                details.setStockQuantity(stock);

                Product updated =
                        productWriteService
                                .updateProduct(productId, details)
                                .orElseThrow();

                assertUpdateState(
                        updated,
                        ProductIdentity.normalizeName(name),
                        ProductIdentity.normalizePackSize(packSize),
                        price,
                        stock);
            });

            return true;

        } catch (DataIntegrityViolationException exception) {

            if (ProductDatabaseConflict.isDuplicateIdentity(
                    exception)) {

                return false;
            }

            throw exception;
        }
    }

    private void assertUpdateState(
            Product product,
            String expectedName,
            String expectedPack,
            double expectedPrice,
            int expectedStock) {

        assertEquals(expectedName, product.getName());

        assertEquals(expectedPack, product.getPackSize());

        assertEquals(
                expectedPrice,
                product.getPrice().doubleValue(),
                0.000001);

        assertEquals(
                expectedStock,
                product.getStockQuantity().intValue());

        assertEquals(Boolean.TRUE, product.getActive());
    }

    private void awaitBothTransactions(
            CyclicBarrier barrier) {

        try {

            barrier.await(10, TimeUnit.SECONDS);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Concurrent test interrupted.",
                    exception);

        } catch (BrokenBarrierException | TimeoutException exception) {

            throw new IllegalStateException(
                    "Concurrent transactions did not synchronize.",
                    exception);
        }
    }


    @Test
    void concurrentAtomicSeedIdenticalProducts()
            throws Exception {

        String name = "Product Seed Concurrency "
                + UUID.randomUUID();

        verifyConcurrentAtomicSeed(
                name,
                name,
                "500 ML",
                "500 ML");
    }

    @Test
    void concurrentAtomicSeedNormalizedProducts()
            throws Exception {

        String name = "Product Seed Concurrency "
                + UUID.randomUUID();

        verifyConcurrentAtomicSeed(
                name,
                "\t" + name.toUpperCase(Locale.ROOT) + "\n",
                "500 ML",
                " 500 ml ");
    }

    @Test
    void concurrentAtomicSeedNullAndBlankPackSizes()
            throws Exception {

        String name = "Product Seed Concurrency "
                + UUID.randomUUID();

        verifyConcurrentAtomicSeed(
                name,
                name,
                null,
                " \t ");
    }

    private void verifyConcurrentAtomicSeed(
            String firstName,
            String secondName,
            String firstPack,
            String secondPack) throws Exception {

        String category = "Seed Concurrency "
                + UUID.randomUUID();

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<Integer> first = executor.submit(
                    () -> attemptAtomicSeed(
                            firstName,
                            category,
                            firstPack,
                            barrier));

            Future<Integer> second = executor.submit(
                    () -> attemptAtomicSeed(
                            secondName,
                            category,
                            secondPack,
                            barrier));

            int firstResult =
                    first.get(30, TimeUnit.SECONDS);

            int secondResult =
                    second.get(30, TimeUnit.SECONDS);

            assertTrue(
                    firstResult == 0 || firstResult == 1);

            assertTrue(
                    secondResult == 0 || secondResult == 1);

            assertEquals(1, firstResult + secondResult);

            assertNotEquals(firstResult, secondResult);

            Long persistedCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.products
                    WHERE category = ?
                    """,
                    Long.class,
                    category);

            assertEquals(1L, persistedCount.longValue());

            assertTrue(
                    productRepository.existsByNormalizedIdentity(
                            firstName,
                            category,
                            firstPack));

        } finally {

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    30, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Atomic seed test workers did not terminate.");
            }

            jdbcTemplate.update(
                    """
                    DELETE FROM public.products
                    WHERE category = ?
                    """,
                    category);

            Long remaining = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM public.products
                    WHERE category = ?
                    """,
                    Long.class,
                    category);

            assertEquals(0L, remaining.longValue());
        }
    }

    private int attemptAtomicSeed(
            String name,
            String category,
            String packSize,
            CyclicBarrier barrier) {

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(20);

        Integer result = transaction.execute(status -> {

            jdbcTemplate.execute(
                    "SET LOCAL lock_timeout = '10s'");

            jdbcTemplate.execute(
                    "SET LOCAL statement_timeout = '15s'");

            awaitBothTransactions(barrier);

            return productRepository.insertSeedProductIfAbsent(
                    name,
                    category,
                    packSize,
                    35.0,
                    "seed-concurrency.png",
                    "3%",
                    "8.5%",
                    "2 days",
                    "Refrigerated",
                    "Concurrent seed test",
                    100,
                    null,
                    true
            );
        });

        assertNotNull(result);

        return result;
    }

}
