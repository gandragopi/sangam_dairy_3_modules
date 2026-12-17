package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.util.ProductDatabaseConflict;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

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
@Transactional
class ProductSeedRepositoryIntegrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String uniqueName() {

        return "Product Seed Test " + UUID.randomUUID();
    }

    private int insert(
            String name,
            String category,
            String packSize,
            double price,
            int stock,
            boolean active) {

        return productRepository.insertSeedProductIfAbsent(
                name,
                category,
                packSize,
                price,
                "test-image.png",
                "3%",
                "8.5%",
                "2 days",
                "Refrigerated",
                "Seed test description",
                stock,
                "{\"test\":true}",
                active
        );
    }

    private long countProducts(String name) {

        Long count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM public.products
                WHERE lower(btrim(name)) =
                      lower(btrim(?))
                """,
                Long.class,
                name);

        return count.longValue();
    }

    @Test
    void insertsNewProduct() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(1L, countProducts(name));
    }

    @Test
    void skipsRepeatedIdenticalProduct() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(0, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(1L, countProducts(name));
    }

    @Test
    void skipsCaseInsensitiveDuplicate() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(0, insert(
                name.toUpperCase(Locale.ROOT),
                "MILK", "500 ml",
                35.0, 100, true));

        assertEquals(1L, countProducts(name));
    }

    @Test
    void skipsWhitespaceEquivalentDuplicate() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(0, insert(
                "\t" + name + "\n",
                " Milk ",
                "\r500 ML\t",
                35.0, 100, true));

        assertEquals(1L, countProducts(name));
    }

    @Test
    void treatsNullAndBlankPackSizesAsEquivalent() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Curd", null,
                30.0, 100, true));

        assertEquals(0, insert(
                name, "Curd", "",
                30.0, 100, true));

        assertEquals(0, insert(
                name, "Curd", " \t\n ",
                30.0, 100, true));

        assertEquals(1L, countProducts(name));
    }

    @Test
    void allowsDifferentPackSizes() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(1, insert(
                name, "Milk", "1 L",
                65.0, 100, true));

        assertEquals(2L, countProducts(name));
    }

    @Test
    void preservesExistingPrice() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                45.0, 100, true));

        assertEquals(0, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        Product saved = productRepository
                .findByNameAndCategory(name, "Milk")
                .orElseThrow();

        assertEquals(45.0, saved.getPrice());
    }

    @Test
    void preservesExistingStockQuantity() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 7, true));

        assertEquals(0, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        Product saved = productRepository
                .findByNameAndCategory(name, "Milk")
                .orElseThrow();

        assertEquals(7, saved.getStockQuantity());
    }

    @Test
    void preservesInactiveProduct() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 10, false));

        assertEquals(0, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        Product saved = productRepository
                .findByNameAndCategory(name, "Milk")
                .orElseThrow();

        assertFalse(saved.isActive());
        assertEquals(10, saved.getStockQuantity());
    }

    @Test
    void preservesExistingProductMetadata() {

        String name = uniqueName();

        Product existing = new Product();

        existing.setName(name);
        existing.setCategory("Milk");
        existing.setPackSize("500 ML");
        existing.setPrice(45.0);
        existing.setStockQuantity(12);
        existing.setActive(false);
        existing.setDescription("Existing description");
        existing.setImage("existing-image.png");

        Product saved =
                productRepository.saveAndFlush(existing);

        assertEquals(0, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        String description = jdbcTemplate.queryForObject(
                """
                SELECT description
                FROM public.products
                WHERE id = ?
                """,
                String.class,
                saved.getId());

        String image = jdbcTemplate.queryForObject(
                """
                SELECT image
                FROM public.products
                WHERE id = ?
                """,
                String.class,
                saved.getId());

        assertEquals("Existing description", description);
        assertEquals("existing-image.png", image);
        assertEquals(1L, countProducts(name));
    }

    @Test
    void persistsSeedMetadataCorrectly() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        Product saved = productRepository
                .findByNameAndCategory(name, "Milk")
                .orElseThrow();

        assertNotNull(saved.getId());
        assertEquals("500 ML", saved.getPackSize());
        assertEquals(35.0, saved.getPrice());
        assertEquals(100, saved.getStockQuantity());
        assertTrue(saved.isActive());
        assertEquals("test-image.png", saved.getImage());
        assertEquals("3%", saved.getFat());
        assertEquals("8.5%", saved.getSnf());
        assertEquals("2 days", saved.getShelfLife());
        assertEquals("Refrigerated", saved.getStorage());
        assertEquals("Seed test description",
                saved.getDescription());
        assertEquals("{\"test\":true}", saved.getVariants());
    }

    @Test
    void duplicateSkipDoesNotAbortTransaction() {

        String firstName = uniqueName();
        String secondName = uniqueName();

        assertEquals(1, insert(
                firstName, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(0, insert(
                firstName, "Milk", "500 ML",
                35.0, 100, true));

        assertEquals(1, insert(
                secondName, "Milk", "500 ML",
                40.0, 100, true));

        assertEquals(1L, countProducts(firstName));
        assertEquals(1L, countProducts(secondName));
    }

    @Test
    void rejectsNegativePrice() {

        String name = uniqueName();

        DataIntegrityViolationException failure =
                assertThrows(
                        DataIntegrityViolationException.class,
                        () -> insert(
                                name, "Milk", "500 ML",
                                -1.0, 100, true));

        assertFalse(
                ProductDatabaseConflict.isDuplicateIdentity(
                        failure));
    }

    @Test
    void rejectsNegativeStock() {

        String name = uniqueName();

        DataIntegrityViolationException failure =
                assertThrows(
                        DataIntegrityViolationException.class,
                        () -> insert(
                                name, "Milk", "500 ML",
                                35.0, -1, true));

        assertFalse(
                ProductDatabaseConflict.isDuplicateIdentity(
                        failure));
    }

    @Test
    void rejectsInvalidDataEvenForExistingIdentity() {

        String name = uniqueName();

        assertEquals(1, insert(
                name, "Milk", "500 ML",
                35.0, 100, true));

        DataIntegrityViolationException failure =
                assertThrows(
                        DataIntegrityViolationException.class,
                        () -> insert(
                                name, "Milk", "500 ML",
                                -1.0, 100, true));

        assertFalse(
                ProductDatabaseConflict.isDuplicateIdentity(
                        failure));
    }
}
