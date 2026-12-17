package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.service.ProductWriteService;
import com.sangam.sangamdairybackend.util.ProductDatabaseConflict;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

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
class ProductRepositoryIntegrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductWriteService productWriteService;

    private String uniqueName() {
        return "Product Integration " + UUID.randomUUID();
    }

    private Product product(
            String name,
            String category,
            String packSize) {

        Product product = new Product();

        product.setName(name);
        product.setCategory(category);
        product.setPackSize(packSize);
        product.setPrice(35.0);
        product.setStockQuantity(100);
        product.setActive(true);

        return product;
    }

    @Test
    void findsExactNormalizedIdentity() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        assertTrue(productRepository.existsByNormalizedIdentity(
                name, "Milk", "500 ML"));
    }

    @Test
    void findsCaseInsensitiveIdentity() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        assertTrue(productRepository.existsByNormalizedIdentity(
                name.toUpperCase(java.util.Locale.ROOT),
                "MILK",
                "500 ml"));
    }

    @Test
    void findsIdentityWithSurroundingWhitespace() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        assertTrue(productRepository.existsByNormalizedIdentity(
                "\t" + name + "\n",
                " Milk ",
                "\r500 ML\t"));
    }

    @Test
    void normalizesWhitespaceInStoredIdentity() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(
                        " " + name + " ",
                        "\tMilk",
                        "500 ML\n"));

        assertTrue(productRepository.existsByNormalizedIdentity(
                name, "Milk", "500 ML"));
    }

    @Test
    void treatsNullAndBlankPackSizesAsSameIdentity() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Curd", null));

        assertTrue(productRepository.existsByNormalizedIdentity(
                name, "Curd", null));

        assertTrue(productRepository.existsByNormalizedIdentity(
                name, "Curd", ""));

        assertTrue(productRepository.existsByNormalizedIdentity(
                name, "Curd", " \t\n "));
    }

    @Test
    void doesNotMatchDifferentPackSize() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        assertFalse(productRepository.existsByNormalizedIdentity(
                name, "Milk", "1 L"));
    }

    @Test
    void excludesCurrentProductFromIdentityLookup() {

        String name = uniqueName();

        Product saved = productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        assertFalse(
                productRepository.existsByNormalizedIdentityExcludingId(
                        name, "Milk", "500 ML", saved.getId()));
    }

    @Test
    void detectsIdentityBelongingToAnotherProduct() {

        String name = uniqueName();

        Product first = productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        productRepository.saveAndFlush(
                product(name, "Milk", "1 L"));

        assertTrue(
                productRepository.existsByNormalizedIdentityExcludingId(
                        name, "Milk", "1 L", first.getId()));
    }

    @Test
    void allowsUpdateWithoutChangingIdentity() {

        String name = uniqueName();

        Product saved = productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        Product details = product(name, "Milk", "500 ML");
        details.setPrice(40.0);
        details.setStockQuantity(0);

        Product updated = productWriteService
                .updateProduct(saved.getId(), details)
                .orElseThrow();

        assertEquals(saved.getId(), updated.getId());
        assertEquals(40.0, updated.getPrice());
        assertEquals(0, updated.getStockQuantity());
    }

    @Test
    void rejectsDuplicateInsertionAndRecognizesDatabaseConflict() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        DataIntegrityViolationException failure = assertThrows(
                DataIntegrityViolationException.class,
                () -> productRepository.saveAndFlush(
                        product(
                                " " + name + " ",
                                "MILK",
                                "500 ml")));

        assertTrue(ProductDatabaseConflict.isDuplicateIdentity(failure));
    }

    @Test
    void rejectsDuplicateUpdateAndRecognizesDatabaseConflict() {

        String name = uniqueName();

        productRepository.saveAndFlush(
                product(name, "Milk", "500 ML"));

        Product second = productRepository.saveAndFlush(
                product(name, "Milk", "1 L"));

        Product details = product(name, "Milk", "500 ML");

        DataIntegrityViolationException failure = assertThrows(
                DataIntegrityViolationException.class,
                () -> productWriteService.updateProduct(
                        second.getId(), details));

        assertTrue(ProductDatabaseConflict.isDuplicateIdentity(failure));
    }

    @Test
    void doesNotMisclassifyNegativePriceViolation() {

        Product invalid = product(
                uniqueName(), "Milk", "500 ML");

        invalid.setPrice(-1.0);

        DataIntegrityViolationException failure = assertThrows(
                DataIntegrityViolationException.class,
                () -> productRepository.saveAndFlush(invalid));

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(failure));
    }

    @Test
    void doesNotMisclassifyNegativeStockViolation() {

        Product invalid = product(
                uniqueName(), "Milk", "500 ML");

        invalid.setStockQuantity(-1);

        DataIntegrityViolationException failure = assertThrows(
                DataIntegrityViolationException.class,
                () -> productRepository.saveAndFlush(invalid));

        assertFalse(ProductDatabaseConflict.isDuplicateIdentity(failure));
    }

    @Test
    void preservesInactiveProductIdentity() {

        String name = uniqueName();

        Product inactive = product(name, "Milk", "500 ML");
        inactive.setActive(false);

        productRepository.saveAndFlush(inactive);

        assertTrue(productRepository.existsByNormalizedIdentity(
                name, "Milk", "500 ML"));

        DataIntegrityViolationException failure = assertThrows(
                DataIntegrityViolationException.class,
                () -> productRepository.saveAndFlush(
                        product(name, "Milk", "500 ML")));

        assertTrue(ProductDatabaseConflict.isDuplicateIdentity(failure));
    }
}
