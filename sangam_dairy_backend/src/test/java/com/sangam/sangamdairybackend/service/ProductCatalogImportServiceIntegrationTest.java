package com.sangam.sangamdairybackend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sangam.sangamdairybackend.ProductDataLoader;
import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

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
class ProductCatalogImportServiceIntegrationTest {

    @Autowired
    private ProductCatalogImportService importService;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationContext applicationContext;

    private String category;

    @BeforeEach
    void prepareTest() {

        category = "Catalog Import Test "
                + UUID.randomUUID();

        assertFalse(
                TransactionSynchronizationManager
                        .isActualTransactionActive(),
                "Tests must not run inside an outer transaction");

        assertEquals(0L, countProducts());
    }

    @AfterEach
    void cleanup() {

        if (category != null) {

            jdbcTemplate.update(
                    """
                    DELETE FROM public.products
                    WHERE category = ?
                    """,
                    category);

            assertEquals(0L, countProducts());
        }
    }

    @Test
    void serviceUsesSpringTransactionalProxy() {

        assertTrue(AopUtils.isAopProxy(importService));

        assertTrue(
                applicationContext
                        .getBeansOfType(ProductDataLoader.class)
                        .isEmpty(),
                "Automatic product seeding must remain disabled");
    }

    @Test
    void validCatalogInsertsAllProducts() throws Exception {

        ArrayNode catalog = catalog(
                product("Milk A", "500 ML", 35),
                product("Milk B", "1 L", 65),
                product("Milk C", "200 ML", 15));

        var result = importCatalog(catalog);

        assertEquals(3, result.inserted());
        assertEquals(0, result.skipped());
        assertEquals(3L, countProducts());
    }

    @Test
    void repeatedCatalogImportSkipsExistingProducts()
            throws Exception {

        ArrayNode catalog = catalog(
                product("Milk A", "500 ML", 35),
                product("Milk B", "1 L", 65));

        var first = importCatalog(catalog);

        var second = importCatalog(catalog);

        assertEquals(2, first.inserted());
        assertEquals(0, first.skipped());

        assertEquals(0, second.inserted());
        assertEquals(2, second.skipped());

        assertEquals(2L, countProducts());
    }

    @Test
    void normalizedDuplicatesAreSkipped()
            throws Exception {

        ArrayNode catalog = catalog(
                product("Milk A", "500 ML", 35),
                product(" \tMILK A\n", " 500 ml ", 99));

        var result = importCatalog(catalog);

        assertEquals(1, result.inserted());
        assertEquals(1, result.skipped());
        assertEquals(1L, countProducts());

        Double price = jdbcTemplate.queryForObject(
                """
                SELECT price
                FROM public.products
                WHERE category = ?
                """,
                Double.class,
                category);

        assertEquals(35.0, price, 0.001);
    }

    @Test
    void existingProductMetadataIsPreserved()
            throws Exception {

        ObjectNode original =
                product("Milk A", "500 ML", 35);

        original.put("description", "Original description");
        original.put("image", "original.png");

        importCatalog(catalog(original));

        jdbcTemplate.update(
                """
                UPDATE public.products
                SET stock_quantity = 17,
                    active = false
                WHERE category = ?
                """,
                category);

        ObjectNode replacement =
                product("Milk A", "500 ML", 99);

        replacement.put("description", "Replacement description");
        replacement.put("image", "replacement.png");

        var result = importCatalog(catalog(replacement));

        assertEquals(0, result.inserted());
        assertEquals(1, result.skipped());
        assertEquals(1L, countProducts());

        var saved = jdbcTemplate.queryForMap(
                """
                SELECT price, stock_quantity,
                       active, description, image
                FROM public.products
                WHERE category = ?
                """,
                category);

        assertEquals(
                35.0,
                ((Number) saved.get("price")).doubleValue(),
                0.001);

        assertEquals(
                17,
                ((Number) saved.get("stock_quantity")).intValue());

        assertEquals(false, saved.get("active"));

        assertEquals(
                "Original description",
                saved.get("description"));

        assertEquals(
                "original.png",
                saved.get("image"));
    }

    @Test
    void invalidPriceRollsBackEarlierInsertions() {

        ArrayNode catalog = catalog(
                product("Valid Milk", "500 ML", 35),
                product("Invalid Milk", "1 L", -10));

        IllegalStateException failure = assertThrows(
                IllegalStateException.class,
                () -> importCatalog(catalog));

        assertEquals(
                "Invalid price in product seed data.",
                failure.getMessage());

        assertEquals(0L, countProducts());
    }

    @Test
    void missingNameRollsBackEarlierInsertions() {

        ObjectNode invalid =
                product("Invalid Milk", "1 L", 65);

        invalid.remove("name");

        ArrayNode catalog = catalog(
                product("Valid Milk", "500 ML", 35),
                invalid);

        IllegalStateException failure = assertThrows(
                IllegalStateException.class,
                () -> importCatalog(catalog));

        assertEquals(
                "Invalid required fields in product seed data.",
                failure.getMessage());

        assertEquals(0L, countProducts());
    }

    @Test
    void databaseFailureRollsBackEarlierInsertions() {

        ArrayNode catalog = catalog(
                product("Valid Milk", "500 ML", 35),
                product("X".repeat(256), "1 L", 65));

        DataIntegrityViolationException failure =
                assertThrows(
                        DataIntegrityViolationException.class,
                        () -> importCatalog(catalog));

        boolean expectedSqlState = false;

        Throwable cause = failure;

        while (cause != null) {

            if (cause instanceof java.sql.SQLException sqlException
                    && "22001".equals(sqlException.getSQLState())) {

                expectedSqlState = true;
                break;
            }

            cause = cause.getCause();
        }

        assertTrue(
                expectedSqlState,
                "Expected PostgreSQL column length violation");

        assertEquals(0L, countProducts());
    }

    @Test
    void malformedJsonIsRejected() {

        assertThrows(
                JsonProcessingException.class,
                () -> importService.importCatalog(
                        input("[{\"name\":")));

        assertEquals(0L, countProducts());
    }

    @Test
    void nonArrayJsonIsRejected() {

        IllegalStateException failure = assertThrows(
                IllegalStateException.class,
                () -> importService.importCatalog(
                        input("{\"name\":\"Milk\"}")));

        assertEquals(
                "Product seed data must be a JSON array.",
                failure.getMessage());

        assertEquals(0L, countProducts());
    }

    @Test
    void emptyCatalogDoesNotInsertProducts()
            throws Exception {

        var result = importService.importCatalog(
                input("[]"));

        assertEquals(0, result.inserted());
        assertEquals(0, result.skipped());
        assertEquals(0L, countProducts());
    }

    @Test
    void nullCatalogInputIsRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> importService.importCatalog(null));

        assertEquals(0L, countProducts());
    }

    private ObjectNode product(
            String name,
            String packSize,
            double price) {

        ObjectNode product =
                objectMapper.createObjectNode();

        product.put("name", name);
        product.put("category", category);
        product.put("packSize", packSize);
        product.put("price", price);

        return product;
    }

    private ArrayNode catalog(ObjectNode... products) {

        ArrayNode catalog =
                objectMapper.createArrayNode();

        for (ObjectNode product : products) {

            catalog.add(product);
        }

        return catalog;
    }

    private ProductCatalogImportService.ImportResult importCatalog(
            ArrayNode catalog) throws Exception {

        return importService.importCatalog(
                new ByteArrayInputStream(
                        objectMapper.writeValueAsBytes(catalog)));
    }

    private ByteArrayInputStream input(String json) {

        return new ByteArrayInputStream(
                json.getBytes(StandardCharsets.UTF_8));
    }

    private long countProducts() {

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.products
                WHERE category = ?
                """,
                Long.class,
                category);

        assertNotNull(count);

        return count;
    }


    @Autowired
    private ProductCatalogLockService catalogLockService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void concurrentIdenticalCatalogs() throws Exception {

        ArrayNode first = catalog(
                product("Milk A", "500 ML", 35),
                product("Milk B", "1 L", 65));

        ArrayNode second = first.deepCopy();

        verifyConcurrentCatalogs(
                first, second, 2, 2);
    }

    @Test
    void concurrentReverseOrderCatalogs() throws Exception {

        ArrayNode first = catalog(
                product("Milk A", "500 ML", 35),
                product("Milk B", "1 L", 65));

        ArrayNode second = catalog(
                product("Milk B", "1 L", 65),
                product("Milk A", "500 ML", 35));

        verifyConcurrentCatalogs(
                first, second, 2, 2);
    }

    @Test
    void concurrentOverlappingCatalogs() throws Exception {

        ArrayNode first = catalog(
                product("Milk A", "500 ML", 35),
                product("Milk B", "1 L", 65));

        ArrayNode second = catalog(
                product("Milk B", "1 L", 65),
                product("Milk C", "200 ML", 15));

        verifyConcurrentCatalogs(
                first, second, 3, 1);
    }

    @Test
    void catalogLockRequiresActiveTransaction() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> catalogLockService.acquireCatalogLock());
    }

    @Test
    void catalogLockIsHeldUntilTransactionCommit() {

        assertEquals(0L, countCatalogLocks());

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(20);

        transaction.executeWithoutResult(status -> {

            catalogLockService.acquireCatalogLock();

            assertEquals(1L, countCurrentTransactionLocks());
        });

        assertEquals(0L, countCatalogLocks());
    }

    @Test
    void catalogLockIsReleasedAfterRollback() {

        assertEquals(0L, countCatalogLocks());

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(20);

        transaction.executeWithoutResult(status -> {

            catalogLockService.acquireCatalogLock();

            assertEquals(1L, countCurrentTransactionLocks());

            status.setRollbackOnly();
        });

        assertEquals(0L, countCatalogLocks());
    }

    private void verifyConcurrentCatalogs(
            ArrayNode first,
            ArrayNode second,
            int expectedInserted,
            int expectedSkipped) throws Exception {

        byte[] firstJson =
                objectMapper.writeValueAsBytes(first);

        byte[] secondJson =
                objectMapper.writeValueAsBytes(second);

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<ProductCatalogImportService.ImportResult>
                    firstFuture = executor.submit(() -> {

                        barrier.await(10, TimeUnit.SECONDS);

                        return importService.importCatalog(
                                new ByteArrayInputStream(firstJson));
                    });

            Future<ProductCatalogImportService.ImportResult>
                    secondFuture = executor.submit(() -> {

                        barrier.await(10, TimeUnit.SECONDS);

                        return importService.importCatalog(
                                new ByteArrayInputStream(secondJson));
                    });

            var firstResult =
                    firstFuture.get(30, TimeUnit.SECONDS);

            var secondResult =
                    secondFuture.get(30, TimeUnit.SECONDS);

            assertEquals(
                    expectedInserted,
                    firstResult.inserted()
                            + secondResult.inserted());

            assertEquals(
                    expectedSkipped,
                    firstResult.skipped()
                            + secondResult.skipped());

            assertEquals(
                    (long) expectedInserted,
                    countProducts());

            assertEquals(0L, countCatalogLocks());

        } finally {

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30, TimeUnit.SECONDS),
                    "Catalog import workers did not terminate");
        }
    }

    private long countCatalogLocks() {

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_catalog.pg_locks
                WHERE locktype = 'advisory'
                  AND database = (
                      SELECT oid
                      FROM pg_catalog.pg_database
                      WHERE datname = current_database()
                  )
                  AND classid = 1396982084::oid
                  AND objid = 1::oid
                  AND objsubid = 2
                """,
                Long.class);

        assertNotNull(count);

        return count;
    }

    private long countCurrentTransactionLocks() {

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_catalog.pg_locks
                WHERE locktype = 'advisory'
                  AND database = (
                      SELECT oid
                      FROM pg_catalog.pg_database
                      WHERE datname = current_database()
                  )
                  AND classid = 1396982084::oid
                  AND objid = 1::oid
                  AND objsubid = 2
                  AND pid = pg_catalog.pg_backend_pid()
                  AND granted = true
                """,
                Long.class);

        assertNotNull(count);

        return count;
    }


    @Test
    void waitingCatalogImportProceedsAfterCommit()
            throws Exception {

        verifyWaitingCatalogImport(false);
    }

    @Test
    void waitingCatalogImportProceedsAfterRollback()
            throws Exception {

        verifyWaitingCatalogImport(true);
    }

    @Test
    void waitingCatalogImportTimesOutSafely()
            throws Exception {

        byte[] json = objectMapper.writeValueAsBytes(
                catalog(product("Milk A", "500 ML", 35)));

        ExecutorService executor =
                Executors.newSingleThreadExecutor();

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(40);

        try {

            transaction.executeWithoutResult(status -> {

                catalogLockService.acquireCatalogLock();

                assertEquals(
                        1L, countCurrentTransactionLocks());

                Future<ProductCatalogImportService.ImportResult>
                        waiting = executor.submit(() ->
                                importService.importCatalog(
                                        new ByteArrayInputStream(json)));

                awaitWaitingCatalogLock();

                ExecutionException failure = assertThrows(
                        ExecutionException.class,
                        () -> waiting.get(
                                20, TimeUnit.SECONDS));

                assertTrue(
                        containsSqlState(failure, "55P03"),
                        "Expected PostgreSQL lock timeout");

                assertEquals(0L, countProducts());

                assertEquals(
                        1L, countCurrentTransactionLocks());
            });

            assertEquals(0L, countCatalogLocks());

            assertEquals(0L, countProducts());

            var retry = importService.importCatalog(
                    new ByteArrayInputStream(json));

            assertEquals(1, retry.inserted());

            assertEquals(0, retry.skipped());

            assertEquals(1L, countProducts());

            assertEquals(0L, countCatalogLocks());

        } finally {

            executor.shutdownNow();

            assertTrue(executor.awaitTermination(
                    30, TimeUnit.SECONDS));
        }
    }

    private void verifyWaitingCatalogImport(
            boolean rollback) throws Exception {

        byte[] json = objectMapper.writeValueAsBytes(
                catalog(product("Milk A", "500 ML", 35)));

        ExecutorService executor =
                Executors.newSingleThreadExecutor();

        TransactionTemplate transaction =
                new TransactionTemplate(transactionManager);

        transaction.setTimeout(30);

        try {

            Future<ProductCatalogImportService.ImportResult>
                    waiting = transaction.execute(status -> {

                catalogLockService.acquireCatalogLock();

                assertEquals(
                        1L, countCurrentTransactionLocks());

                Future<ProductCatalogImportService.ImportResult>
                        future = executor.submit(() ->
                                importService.importCatalog(
                                        new ByteArrayInputStream(json)));

                awaitWaitingCatalogLock();

                assertFalse(
                        future.isDone(),
                        "Import must wait for the catalog lock");

                assertEquals(0L, countProducts());

                if (rollback) {

                    status.setRollbackOnly();
                }

                return future;
            });

            assertNotNull(waiting);

            var result = waiting.get(
                    20, TimeUnit.SECONDS);

            assertEquals(1, result.inserted());

            assertEquals(0, result.skipped());

            assertEquals(1L, countProducts());

            assertEquals(0L, countCatalogLocks());

        } finally {

            executor.shutdownNow();

            assertTrue(executor.awaitTermination(
                    30, TimeUnit.SECONDS));
        }
    }

    private void awaitWaitingCatalogLock() {

        long deadline = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(5);

        while (System.nanoTime() < deadline) {

            Long waiting = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM pg_catalog.pg_locks
                    WHERE locktype = 'advisory'
                      AND database = (
                          SELECT oid
                          FROM pg_catalog.pg_database
                          WHERE datname = current_database()
                      )
                      AND classid = 1396982084::oid
                      AND objid = 1::oid
                      AND objsubid = 2
                      AND granted = false
                      AND pid <> pg_catalog.pg_backend_pid()
                    """,
                    Long.class);

            if (waiting != null && waiting > 0) {

                return;
            }

            try {

                Thread.sleep(25);

            } catch (InterruptedException exception) {

                Thread.currentThread().interrupt();

                throw new AssertionError(
                        "Interrupted while observing lock contention",
                        exception);
            }
        }

        throw new AssertionError(
                "No waiting catalog advisory lock was observed");
    }

    private boolean containsSqlState(
            Throwable failure,
            String expectedState) {

        java.util.Set<Throwable> visited =
                java.util.Collections.newSetFromMap(
                        new java.util.IdentityHashMap<>());

        Throwable current = failure;

        while (current != null && visited.add(current)) {

            if (current instanceof java.sql.SQLException sql
                    && expectedState.equals(sql.getSQLState())) {

                return true;
            }

            current = current.getCause();
        }

        return false;
    }


    @Test
    void checkedExceptionRollsBackEarlierInsertions()
            throws Exception {

        ObjectNode first =
                product("Valid Milk", "500 ML", 35);

        ObjectNode second =
                product("Second Milk", "1 L", 65);

        second.putArray("variants")
                .add("CHECKED_EXCEPTION_TEST");

        ArrayNode catalog = catalog(first, second);

        byte[] json =
                objectMapper.writeValueAsBytes(catalog);

        JsonProcessingException expectedFailure =
                new JsonProcessingException(
                        "Simulated catalog serialization failure") {
                };

        java.util.concurrent.atomic.AtomicBoolean
                failureTriggered =
                new java.util.concurrent.atomic.AtomicBoolean(false);

        org.mockito.Mockito.doAnswer(invocation -> {

            assertTrue(
                    TransactionSynchronizationManager
                            .isActualTransactionActive());

            assertEquals(
                    1L,
                    countProducts(),
                    "First product must already exist inside the transaction");

            assertEquals(
                    1L,
                    countCurrentTransactionLocks(),
                    "Catalog advisory lock must be held");

            failureTriggered.set(true);

            throw expectedFailure;

        }).when(objectMapper).writeValueAsString(
                org.mockito.ArgumentMatchers.argThat(
                        value -> value instanceof ArrayNode array
                                && array.size() == 1
                                && "CHECKED_EXCEPTION_TEST".equals(
                                        array.get(0).asText())
                )
        );

        try {

            JsonProcessingException actualFailure =
                    assertThrows(
                            JsonProcessingException.class,
                            () -> importService.importCatalog(
                                    new ByteArrayInputStream(json)));

            assertSame(expectedFailure, actualFailure);

            assertTrue(
                    failureTriggered.get(),
                    "Checked exception must occur after the first insertion");

            assertEquals(
                    0L,
                    countProducts(),
                    "Checked exception must roll back the first insertion");

            assertEquals(0L, countCatalogLocks());

            assertFalse(
                    TransactionSynchronizationManager
                            .isActualTransactionActive());

        } finally {

            org.mockito.Mockito.reset(objectMapper);
        }

        var retry = importCatalog(catalog);

        assertEquals(2, retry.inserted());

        assertEquals(0, retry.skipped());

        assertEquals(2L, countProducts());

        assertEquals(0L, countCatalogLocks());
    }
}
