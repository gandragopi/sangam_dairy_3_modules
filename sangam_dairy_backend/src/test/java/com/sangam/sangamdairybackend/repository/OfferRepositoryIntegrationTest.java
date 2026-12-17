package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Offer;
import com.sangam.sangamdairybackend.controller.OfferController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test",
        "spring.datasource.username=sangam_dairy_customer_security_test_user",
        "spring.datasource.password=${CUSTOMER_SECURITY_TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.flyway.clean-disabled=true",
        "spring.flyway.validate-on-migrate=true",
        "spring.flyway.baseline-on-migrate=false",
        "spring.flyway.out-of-order=false",
        "spring.sql.init.mode=never",
        "app.seed.products.enabled=false"
})
@Transactional
class OfferRepositoryIntegrationTest {

    @Autowired
    private OfferRepository repository;

    @Autowired
    private OfferController controller;

    @Test
    void shouldListActiveOffersAndExcludeInactiveOffers() {
        Offer active = createOffer(true);
        Offer inactive = createOffer(false);

        var results = controller.getAllOffers();

        assertTrue(results.stream().anyMatch(
                offer -> active.getId().equals(offer.getId())
        ));

        assertFalse(results.stream().anyMatch(
                offer -> inactive.getId().equals(offer.getId())
        ));

        assertTrue(results.stream().allMatch(Offer::isActive));
    }

    @Test
    void shouldVerifyActiveOfferUsingExactCode() {
        Offer active = createOffer(true);

        Offer result = controller.verifyOffer(active.getCode());

        assertEquals(active.getId(), result.getId());
        assertEquals(active.getCode(), result.getCode());
        assertEquals(active.getTitle(), result.getTitle());
        assertEquals(active.getDescription(), result.getDescription());
        assertEquals(active.getDiscountAmount(), result.getDiscountAmount());
        assertEquals(active.getMinOrderValue(), result.getMinOrderValue());
        assertTrue(result.isActive());
    }

    @Test
    void shouldRejectInactiveOfferWithoutDeletingIt() {
        Offer inactive = createOffer(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.verifyOffer(inactive.getCode())
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Offer not found.", exception.getReason());

        Offer preserved = repository.findByCode(
                inactive.getCode()
        ).orElseThrow();

        assertEquals(inactive.getId(), preserved.getId());
        assertFalse(preserved.isActive());
    }

    @Test
    void shouldRejectUnknownOfferCode() {
        String unknown = "UNKNOWN_" + UUID.randomUUID();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.verifyOffer(unknown)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Offer not found.", exception.getReason());
    }

    @Test
    void shouldPreserveCaseSensitiveCodeMatching() {
        Offer active = createOffer(true);

        String differentCase = active.getCode().toLowerCase(
                java.util.Locale.ROOT
        );

        assertNotEquals(active.getCode(), differentCase);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.verifyOffer(differentCase)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    private Offer createOffer(boolean active) {
        Offer offer = new Offer();

        offer.setCode("TEST_" + UUID.randomUUID());
        offer.setTitle("Synthetic offer");
        offer.setDescription("Offer visibility integration test");
        offer.setDiscountAmount(new BigDecimal("10.00"));
        offer.setMinOrderValue(new BigDecimal("100.00"));
        offer.setActive(active);

        return repository.saveAndFlush(offer);
    }
}
