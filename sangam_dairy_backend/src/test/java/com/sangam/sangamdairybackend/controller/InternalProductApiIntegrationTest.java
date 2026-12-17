package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
        "spring.jpa.show-sql=false",
        "app.seed.products.enabled=false",
        "app.mail.enabled=false",
        "app.sms.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
class InternalProductApiIntegrationTest {

    private static final String PRODUCT_URL =
            "/api/internal/products";

    private static final byte[] SIGNING_KEY =
            generateSigningKey();

    private static byte[] generateSigningKey() {

        byte[] key = new byte[32];

        new SecureRandom().nextBytes(key);

        return key;
    }

    @DynamicPropertySource
    static void configureServiceJwt(
            DynamicPropertyRegistry registry) {

        registry.add(
                "INTERNAL_SERVICE_JWT_SECRET",
                () -> Base64.getEncoder()
                        .encodeToString(SIGNING_KEY)
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private String category;

    @BeforeEach
    void prepareFixtures() {

        category = "Product API Test " + UUID.randomUUID();

        assertFalse(
                TransactionSynchronizationManager
                        .isActualTransactionActive());

        assertEquals(0L, countProducts());
    }

    @AfterEach
    void cleanupFixtures() {

        jdbcTemplate.update(
                "DELETE FROM public.products WHERE category = ?",
                category
        );

        assertEquals(0L, countProducts());
    }

    @Test
    void missingAuthenticationCannotReadProducts()
            throws Exception {

        mockMvc.perform(get(PRODUCT_URL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingAuthenticationCannotCreateProducts()
            throws Exception {

        mockMvc.perform(post(PRODUCT_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", 35.0, 10)))
                .andExpect(status().isUnauthorized());

        assertEquals(0L, countProducts());
    }

    @Test
    void invalidSignatureCannotCreateProducts()
            throws Exception {

        String token = token(
                "products:write",
                generateSigningKey(),
                "sangam-dairy-admin",
                "sangam-dairy-customer"
        );

        mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", 35.0, 10)))
                .andExpect(status().isUnauthorized());

        assertEquals(0L, countProducts());
    }

    @Test
    void wrongIssuerCannotCreateProducts()
            throws Exception {

        String token = token(
                "products:write",
                SIGNING_KEY,
                "untrusted-issuer",
                "sangam-dairy-customer"
        );

        mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", 35.0, 10)))
                .andExpect(status().isUnauthorized());

        assertEquals(0L, countProducts());
    }

    @Test
    void wrongAudienceCannotCreateProducts()
            throws Exception {

        String token = token(
                "products:write",
                SIGNING_KEY,
                "sangam-dairy-admin",
                "untrusted-audience"
        );

        mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", 35.0, 10)))
                .andExpect(status().isUnauthorized());

        assertEquals(0L, countProducts());
    }

    @Test
    void readScopeCannotCreateProducts()
            throws Exception {

        mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization("products:read"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", 35.0, 10)))
                .andExpect(status().isForbidden());

        assertEquals(0L, countProducts());
    }

    @Test
    void validWriteTokenCreatesPersistedProduct()
            throws Exception {

        long id = createProduct(" Milk A ", " 500 ML ", 35.0, 10);

        assertEquals(1L, countProducts());

        assertEquals(
                "Milk A",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM public.products WHERE id = ?",
                        String.class,
                        id
                )
        );

        assertEquals(
                "500 ML",
                jdbcTemplate.queryForObject(
                        "SELECT pack_size FROM public.products WHERE id = ?",
                        String.class,
                        id
                )
        );
    }

    @Test
    void validReadTokenCanReadPersistedProduct()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        mockMvc.perform(get(PRODUCT_URL + "/{id}", id)
                        .header("Authorization", authorization("products:read")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Milk A"))
                .andExpect(jsonPath("$.price").value(35.0));
    }

    @Test
    void normalizedDuplicateCreationReturnsSanitizedConflict()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        assertConflict(
                mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(" milk a ", " 500 ml ", 99.0, 50)))
        );

        assertEquals(1L, countProducts());

        assertProductUnchanged(id, "Milk A", 35.0, 10);
    }

    @Test
    void conflictingUpdatePreservesBothProducts()
            throws Exception {

        long firstId =
                createProduct("Milk A", "500 ML", 35.0, 10);

        long secondId =
                createProduct("Milk B", "500 ML", 40.0, 20);

        assertConflict(
                mockMvc.perform(put(PRODUCT_URL + "/{id}", secondId)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(" milk a ", "500 ml", 99.0, 50)))
        );

        assertEquals(2L, countProducts());

        assertProductUnchanged(firstId, "Milk A", 35.0, 10);
        assertProductUnchanged(secondId, "Milk B", 40.0, 20);
    }

    @Test
    void productCanUpdateItsOwnNormalizedIdentity()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(" milk a ", "500 ml", 45.0, 25)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.price").value(45.0));

        assertEquals(1L, countProducts());

        assertProductUnchanged(id, "milk a", 45.0, 25);
    }

    @Test
    void negativeStockIsRejectedWithoutPersistence()
            throws Exception {

        mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", 35.0, -1)))
                .andExpect(status().isBadRequest());

        assertEquals(0L, countProducts());
    }

    @Test
    void negativePriceIsRejectedWithoutPersistence()
            throws Exception {

        mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Milk A", "500 ML", -1.0, 10)))
                .andExpect(status().isBadRequest());

        assertEquals(0L, countProducts());
    }

    @Test
    void softDeletedProductIdentityRemainsReserved()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        mockMvc.perform(delete(PRODUCT_URL + "/{id}", id)
                        .header("Authorization", authorization("products:write")))
                .andExpect(status().isNoContent());

        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT active FROM public.products WHERE id = ?",
                        Boolean.class,
                        id
                )
        );

        assertConflict(
                mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("milk a", "500 ml", 99.0, 50)))
        );

        assertEquals(1L, countProducts());

        assertProductUnchanged(id, "Milk A", 35.0, 10);
    }

    @Test
    void concurrentIdenticalCreationReturnsOneConflict()
            throws Exception {

        verifyConcurrentCreation(
                "Milk A",
                "Milk A",
                "500 ML",
                "500 ML"
        );
    }

    @Test
    void concurrentNormalizedCreationReturnsOneConflict()
            throws Exception {

        verifyConcurrentCreation(
                "Milk A",
                " milk a ",
                "500 ML",
                " 500 ml "
        );
    }

    @Test
    void concurrentNullAndBlankPackCreationReturnsOneConflict()
            throws Exception {

        verifyConcurrentCreation(
                "Milk A",
                "milk a",
                null,
                " \t "
        );
    }

    @Test
    void concurrentConflictingUpdatesPreserveLosingProduct()
            throws Exception {

        long firstId =
                createProduct("Milk A", "500 ML", 35.0, 10);

        long secondId =
                createProduct("Milk B", "500 ML", 40.0, 20);

        String authorization =
                authorization("products:write");

        String firstBody =
                productJson("Milk C", "500 ML", 55.0, 30);

        String secondBody =
                productJson(" milk c ", "500 ml", 65.0, 40);

        ResultActions[] responses = executeConcurrently(
                () -> mockMvc.perform(
                        put(PRODUCT_URL + "/{id}", firstId)
                                .header("Authorization", authorization)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(firstBody)),
                () -> mockMvc.perform(
                        put(PRODUCT_URL + "/{id}", secondId)
                                .header("Authorization", authorization)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(secondBody))
        );

        int firstStatus = responseStatus(responses[0]);

        int secondStatus = responseStatus(responses[1]);

        assertTrue(
                (firstStatus == 200 && secondStatus == 409)
                || (firstStatus == 409 && secondStatus == 200),
                "Expected exactly one successful update and one conflict."
        );

        if (firstStatus == 200) {

            assertConflict(responses[1]);

            assertProductUnchanged(
                    firstId, "Milk C", 55.0, 30);

            assertProductUnchanged(
                    secondId, "Milk B", 40.0, 20);

        } else {

            assertConflict(responses[0]);

            assertProductUnchanged(
                    firstId, "Milk A", 35.0, 10);

            assertProductUnchanged(
                    secondId, "milk c", 65.0, 40);
        }

        assertEquals(2L, countProducts());

        assertEquals(1L, countNormalizedName("Milk C"));
    }

    private void verifyConcurrentCreation(
            String firstName,
            String secondName,
            String firstPack,
            String secondPack) throws Exception {

        String authorization =
                authorization("products:write");

        String firstBody =
                productJson(firstName, firstPack, 35.0, 10);

        String secondBody =
                productJson(secondName, secondPack, 45.0, 20);

        ResultActions[] responses = executeConcurrently(
                () -> mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody)),
                () -> mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondBody))
        );

        int firstStatus = responseStatus(responses[0]);

        int secondStatus = responseStatus(responses[1]);

        assertTrue(
                (firstStatus == 201 && secondStatus == 409)
                || (firstStatus == 409 && secondStatus == 201),
                "Expected exactly one successful creation and one conflict."
        );

        if (firstStatus == 201) {

            assertConflict(responses[1]);

            long id = responseProductId(responses[0]);

            assertProductUnchanged(
                    id, firstName.trim(), 35.0, 10);

        } else {

            assertConflict(responses[0]);

            long id = responseProductId(responses[1]);

            assertProductUnchanged(
                    id, secondName.trim(), 45.0, 20);
        }

        assertEquals(1L, countProducts());
    }

    private ResultActions[] executeConcurrently(
            Callable<ResultActions> firstRequest,
            Callable<ResultActions> secondRequest)
            throws Exception {

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<ResultActions> first =
                    executor.submit(() -> {

                        barrier.await(10, TimeUnit.SECONDS);

                        return firstRequest.call();
                    });

            Future<ResultActions> second =
                    executor.submit(() -> {

                        barrier.await(10, TimeUnit.SECONDS);

                        return secondRequest.call();
                    });

            return new ResultActions[] {
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            };

        } finally {

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    30, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Concurrent HTTP test workers did not terminate."
                );
            }
        }
    }

    private int responseStatus(ResultActions response) {

        return response.andReturn()
                .getResponse()
                .getStatus();
    }

    private long responseProductId(
            ResultActions response) throws Exception {

        return objectMapper.readTree(
                response.andReturn()
                        .getResponse()
                        .getContentAsString()
        ).get("id").asLong();
    }

    private long countNormalizedName(String name) {

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.products
                WHERE category = ?
                  AND lower(btrim(name)) = lower(btrim(?))
                """,
                Long.class,
                category,
                name
        );

        assertNotNull(count);

        return count;
    }

    @Test
    void omittedStockAndActivePreserveExistingValues()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        jdbcTemplate.update(
                "UPDATE public.products SET active = false WHERE id = ?",
                id);

        ObjectNode details = objectMapper.createObjectNode();

        details.put("name", "Milk A");
        details.put("category", category);
        details.put("packSize", "500 ML");
        details.put("price", 45.0);

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertProductUnchanged(id, "Milk A", 45.0, 10);

        assertEquals(Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT active FROM public.products WHERE id = ?",
                        Boolean.class,
                        id));
    }

    @Test
    void explicitNullStockAndActivePreserveExistingValues()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        ObjectNode details = objectMapper.createObjectNode();

        details.put("name", "Milk A");
        details.put("category", category);
        details.put("packSize", "500 ML");
        details.put("price", 45.0);
        details.putNull("stockQuantity");
        details.putNull("active");

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertProductUnchanged(id, "Milk A", 45.0, 10);

        assertEquals(Boolean.TRUE,
                jdbcTemplate.queryForObject(
                        "SELECT active FROM public.products WHERE id = ?",
                        Boolean.class,
                        id));
    }

    @Test
    void explicitZeroStockAndFalseActiveArePersisted()
            throws Exception {

        long id = createProduct("Milk A", "500 ML", 35.0, 10);

        ObjectNode details = objectMapper.createObjectNode();

        details.put("name", "Milk A");
        details.put("category", category);
        details.put("packSize", "500 ML");
        details.put("price", 45.0);
        details.put("stockQuantity", 0);
        details.put("active", false);

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertProductUnchanged(id, "Milk A", 45.0, 0);

        assertEquals(Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT active FROM public.products WHERE id = ?",
                        Boolean.class,
                        id));
    }

    @Test
    void databaseRemainsUsableAfterConcurrentUpdateConflict()
            throws Exception {

        concurrentConflictingUpdatesPreserveLosingProduct();

        long id = createProduct(
                "Recovery Milk", "1 L", 75.0, 15);

        assertProductUnchanged(
                id, "Recovery Milk", 75.0, 15);

        ObjectNode details = objectMapper.createObjectNode();

        details.put("name", "Recovery Milk");
        details.put("category", category);
        details.put("packSize", "1 L");
        details.put("price", 80.0);
        details.put("stockQuantity", 12);
        details.put("active", true);

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertProductUnchanged(
                id, "Recovery Milk", 80.0, 12);

        assertEquals(3, countProducts());
    }

    @Test
    void omittedMetadataPreservesExistingValues()
            throws Exception {

        long id = createProduct(
                "Metadata Milk", "500 ML", 35.0, 10);

        populateProductMetadata(id);

        ObjectNode details = metadataUpdateRequest();

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertProductUnchanged(
                id, "Metadata Milk", 45.0, 10);

        assertEquals(
                "Original description",
                readProductMetadata(id, "description"));

        assertEquals(
                "original-image.png",
                readProductMetadata(id, "image"));

        assertEquals(
                "3.0%",
                readProductMetadata(id, "fat"));

        assertEquals(
                "8.5%",
                readProductMetadata(id, "snf"));

        assertEquals(
                "72 hours",
                readProductMetadata(id, "shelf_life"));

        assertEquals(
                "Below 5 C",
                readProductMetadata(id, "storage"));

        assertEquals(
                "Original variants",
                readProductMetadata(id, "variants"));
    }

    @Test
    void explicitNullMetadataClearsOnlyRequestedFields()
            throws Exception {

        long id = createProduct(
                "Metadata Milk", "500 ML", 35.0, 10);

        populateProductMetadata(id);

        ObjectNode details = metadataUpdateRequest();

        details.putNull("fat");
        details.putNull("storage");
        details.putNull("image");

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertNull(readProductMetadata(id, "fat"));
        assertNull(readProductMetadata(id, "storage"));
        assertNull(readProductMetadata(id, "image"));

        assertEquals(
                "8.5%",
                readProductMetadata(id, "snf"));

        assertEquals(
                "72 hours",
                readProductMetadata(id, "shelf_life"));

        assertEquals(
                "Original variants",
                readProductMetadata(id, "variants"));

        assertEquals(
                "Original description",
                readProductMetadata(id, "description"));

        assertProductUnchanged(
                id, "Metadata Milk", 45.0, 10);
    }

    @Test
    void suppliedMetadataUpdatesOnlyRequestedFields()
            throws Exception {

        long id = createProduct(
                "Metadata Milk", "500 ML", 35.0, 10);

        populateProductMetadata(id);

        ObjectNode details = metadataUpdateRequest();

        details.put("fat", "4.5%");
        details.put("shelfLife", "96 hours");
        details.put("description", "Updated description");

        mockMvc.perform(put(PRODUCT_URL + "/{id}", id)
                        .header("Authorization",
                                authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(details.toString()))
                .andExpect(status().isOk());

        assertEquals(
                "4.5%",
                readProductMetadata(id, "fat"));

        assertEquals(
                "96 hours",
                readProductMetadata(id, "shelf_life"));

        assertEquals(
                "Updated description",
                readProductMetadata(id, "description"));

        assertEquals(
                "8.5%",
                readProductMetadata(id, "snf"));

        assertEquals(
                "Below 5 C",
                readProductMetadata(id, "storage"));

        assertEquals(
                "original-image.png",
                readProductMetadata(id, "image"));

        assertEquals(
                "Original variants",
                readProductMetadata(id, "variants"));

        assertProductUnchanged(
                id, "Metadata Milk", 45.0, 10);
    }

    @Test
    void concurrentIndependentMetadataUpdatesPreserveBothChanges()
            throws Exception {

        long id = createProduct(
                "Metadata Milk", "500 ML", 35.0, 10);

        populateProductMetadata(id);

        ObjectNode first = metadataUpdateRequest();
        first.put("fat", "4.5%");

        ObjectNode second = metadataUpdateRequest();
        second.put("snf", "9.0%");

        executeConcurrentMetadataUpdates(id, first, second);

        assertEquals("4.5%",
                readProductMetadata(id, "fat"));

        assertEquals("9.0%",
                readProductMetadata(id, "snf"));

        assertEquals("Original description",
                readProductMetadata(id, "description"));

        assertEquals("original-image.png",
                readProductMetadata(id, "image"));

        assertEquals("72 hours",
                readProductMetadata(id, "shelf_life"));

        assertEquals("Below 5 C",
                readProductMetadata(id, "storage"));

        assertEquals("Original variants",
                readProductMetadata(id, "variants"));

        assertProductUnchanged(
                id, "Metadata Milk", 45.0, 10);

        assertEquals(1L, countProducts());
    }

    @Test
    void concurrentMetadataClearAndUpdatePreserveBothChanges()
            throws Exception {

        long id = createProduct(
                "Metadata Milk", "500 ML", 35.0, 10);

        populateProductMetadata(id);

        ObjectNode first = metadataUpdateRequest();
        first.putNull("image");

        ObjectNode second = metadataUpdateRequest();
        second.put("shelfLife", "96 hours");

        executeConcurrentMetadataUpdates(id, first, second);

        assertNull(readProductMetadata(id, "image"));

        assertEquals("96 hours",
                readProductMetadata(id, "shelf_life"));

        assertEquals("3.0%",
                readProductMetadata(id, "fat"));

        assertEquals("8.5%",
                readProductMetadata(id, "snf"));

        assertEquals("Original description",
                readProductMetadata(id, "description"));

        assertEquals("Below 5 C",
                readProductMetadata(id, "storage"));

        assertEquals("Original variants",
                readProductMetadata(id, "variants"));

        assertProductUnchanged(
                id, "Metadata Milk", 45.0, 10);

        assertEquals(1L, countProducts());
    }

    @Test
    void concurrentMetadataAndInventoryUpdatesPreserveBothChanges()
            throws Exception {

        long id = createProduct(
                "Metadata Milk", "500 ML", 35.0, 10);

        populateProductMetadata(id);

        ObjectNode first = metadataUpdateRequest();
        first.put("description", "Updated description");

        ObjectNode second = metadataUpdateRequest();
        second.put("stockQuantity", 0);
        second.put("active", false);

        executeConcurrentMetadataUpdates(id, first, second);

        assertEquals("Updated description",
                readProductMetadata(id, "description"));

        assertEquals("original-image.png",
                readProductMetadata(id, "image"));

        assertEquals("3.0%",
                readProductMetadata(id, "fat"));

        assertEquals("8.5%",
                readProductMetadata(id, "snf"));

        assertEquals("72 hours",
                readProductMetadata(id, "shelf_life"));

        assertEquals("Below 5 C",
                readProductMetadata(id, "storage"));

        assertEquals("Original variants",
                readProductMetadata(id, "variants"));

        assertProductUnchanged(
                id, "Metadata Milk", 45.0, 0);

        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        """
                        SELECT active
                        FROM public.products
                        WHERE id = ? AND category = ?
                        """,
                        Boolean.class,
                        id,
                        category));

        assertEquals(1L, countProducts());
    }

    private void executeConcurrentMetadataUpdates(
            long id,
            ObjectNode first,
            ObjectNode second) throws Exception {

        String authorization =
                authorization("products:write");

        String firstBody = first.toString();
        String secondBody = second.toString();

        ResultActions[] responses = executeConcurrently(
                () -> mockMvc.perform(
                        put(PRODUCT_URL + "/{id}", id)
                                .header("Authorization", authorization)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(firstBody)),
                () -> mockMvc.perform(
                        put(PRODUCT_URL + "/{id}", id)
                                .header("Authorization", authorization)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(secondBody))
        );

        responses[0]
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        responses[1]
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
    }


    private ObjectNode metadataUpdateRequest() {

        ObjectNode details = objectMapper.createObjectNode();

        details.put("name", "Metadata Milk");
        details.put("category", category);
        details.put("packSize", "500 ML");
        details.put("price", 45.0);

        return details;
    }

    private void populateProductMetadata(long id) {

        int updated = jdbcTemplate.update(
                """
                UPDATE public.products
                SET description = ?,
                    image = ?,
                    fat = ?,
                    snf = ?,
                    shelf_life = ?,
                    storage = ?,
                    variants = ?
                WHERE id = ? AND category = ?
                """,
                "Original description",
                "original-image.png",
                "3.0%",
                "8.5%",
                "72 hours",
                "Below 5 C",
                "Original variants",
                id,
                category);

        assertEquals(1, updated);
    }

    private String readProductMetadata(
            long id,
            String column) {

        String sql = switch (column) {
            case "description" ->
                    "SELECT description";
            case "image" ->
                    "SELECT image";
            case "fat" ->
                    "SELECT fat";
            case "snf" ->
                    "SELECT snf";
            case "shelf_life" ->
                    "SELECT shelf_life";
            case "storage" ->
                    "SELECT storage";
            case "variants" ->
                    "SELECT variants";
            default ->
                    throw new IllegalArgumentException(
                            "Unsupported metadata column.");
        };

        return jdbcTemplate.queryForObject(
                sql + " FROM public.products"
                        + " WHERE id = ? AND category = ?",
                String.class,
                id,
                category);
    }

    private long createProduct(
            String name,
            String packSize,
            double price,
            int stock) throws Exception {

        String response = mockMvc.perform(post(PRODUCT_URL)
                        .header("Authorization", authorization("products:write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(name, packSize, price, stock)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response)
                .get("id")
                .asLong();
    }

    private String productJson(
            String name,
            String packSize,
            double price,
            int stock) throws Exception {

        ObjectNode product = objectMapper.createObjectNode();

        product.put("name", name);
        product.put("category", category);
        product.put("packSize", packSize);
        product.put("price", price);
        product.put("stockQuantity", stock);
        product.put("active", true);

        return objectMapper.writeValueAsString(product);
    }

    private void assertConflict(
            ResultActions response) throws Exception {

        response.andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error")
                        .value("Request conflicts with current data."))
                .andExpect(header().string(
                        "Cache-Control",
                        containsString("no-store")))
                .andExpect(content().string(
                        not(containsString("uq_products_normalized_identity"))))
                .andExpect(content().string(
                        not(containsString("23505"))));
    }

    private void assertProductUnchanged(
            long id,
            String name,
            double price,
            int stock) {

        jdbcTemplate.queryForObject(
                """
                SELECT name, price, stock_quantity
                FROM public.products
                WHERE id = ? AND category = ?
                """,
                (result, rowNumber) -> {

                    assertEquals(name, result.getString("name"));

                    assertEquals(
                            price,
                            result.getDouble("price"),
                            0.000001
                    );

                    assertEquals(
                            stock,
                            result.getInt("stock_quantity")
                    );

                    return Boolean.TRUE;
                },
                id,
                category
        );
    }

    private long countProducts() {

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM public.products WHERE category = ?",
                Long.class,
                category
        );

        assertNotNull(count);

        return count;
    }

    private String authorization(String scope)
            throws Exception {

        return "Bearer " + token(
                scope,
                SIGNING_KEY,
                "sangam-dairy-admin",
                "sangam-dairy-customer"
        );
    }

    private String token(
            String scope,
            byte[] key,
            String issuer,
            String audience) throws Exception {

        Instant now = Instant.now();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("admin-backend")
                .audience(audience)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(120)))
                .jwtID(UUID.randomUUID().toString())
                .claim("scope", scope)
                .build();

        SignedJWT jwt = new SignedJWT(
                new JWSHeader(JWSAlgorithm.HS256),
                claims
        );

        jwt.sign(new MACSigner(key));

        return jwt.serialize();
    }
}