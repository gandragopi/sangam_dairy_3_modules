package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Product;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductPricingServiceTest {

    private final ProductPricingService service =
            new ProductPricingService();

    private Product standardProduct() {

        Product product = mock(Product.class);

        when(product.isActive()).thenReturn(true);
        when(product.getPackSize()).thenReturn("500 ML");
        when(product.getPrice()).thenReturn(30.0);

        return product;
    }

    private Product variantProduct(String variants) {

        Product product = standardProduct();

        when(product.getVariants()).thenReturn(variants);

        return product;
    }

    @Test
    void resolvesStandardProductPrice() {

        assertEquals(
                new BigDecimal("30.00"),
                service.resolveProductPrice(
                        standardProduct(),
                        "500 ML"
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "500ml",
            "500 ML",
            "500 ml",
            " 500 ML ",
            "500\tML"
    })
    void normalizesPackSize(String packSize) {

        assertEquals(
                new BigDecimal("30.00"),
                service.resolveProductPrice(
                        standardProduct(),
                        packSize
                )
        );
    }

    @Test
    void rejectsNullProduct() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        null,
                        "500 ML"
                )
        );
    }

    @Test
    void rejectsInactiveProduct() {

        Product product = standardProduct();

        when(product.isActive()).thenReturn(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void rejectsMissingPackSize(String packSize) {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        standardProduct(),
                        packSize
                )
        );
    }

    @Test
    void rejectsOversizedPackSize() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        standardProduct(),
                        "A".repeat(256)
                )
        );
    }

    @Test
    void rejectsIncorrectPackSize() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        standardProduct(),
                        "1 L"
                )
        );
    }

    @Test
    void rejectsMissingStoredPackSize() {

        Product product = standardProduct();

        when(product.getPackSize()).thenReturn(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void rejectsNullStandardPrice() {

        Product product = standardProduct();

        when(product.getPrice()).thenReturn(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @ParameterizedTest
    @ValueSource(doubles = {
            0.0,
            -1.0,
            0.001,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
    })
    void rejectsInvalidStandardPrices(double price) {

        Product product = standardProduct();

        when(product.getPrice()).thenReturn(price);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void roundsStandardPriceToTwoDecimalPlaces() {

        Product product = standardProduct();

        when(product.getPrice()).thenReturn(30.125);

        assertEquals(
                new BigDecimal("30.13"),
                service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void resolvesVariantUsingPackSize() {

        Product product = variantProduct("""
                [
                    {"packSize":"500 ML","price":35},
                    {"packSize":"1 L","price":65}
                ]
                """);

        assertEquals(
                new BigDecimal("65.00"),
                service.resolveProductPrice(
                        product,
                        "1l"
                )
        );
    }

    @Test
    void resolvesVariantUsingLabel() {

        Product product = variantProduct("""
                [
                    {"label":"500 ML","price":35.25}
                ]
                """);

        assertEquals(
                new BigDecimal("35.25"),
                service.resolveProductPrice(
                        product,
                        "500ml"
                )
        );
    }

    @Test
    void prefersPackSizeOverLabel() {

        Product product = variantProduct("""
                [
                    {
                        "packSize":"500 ML",
                        "label":"1 L",
                        "price":35
                    }
                ]
                """);

        assertEquals(
                new BigDecimal("35.00"),
                service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "1 L"
                )
        );
    }

    @Test
    void preservesDecimalPrecisionForVariants() {

        Product product = variantProduct("""
                [
                    {"packSize":"500 ML","price":35.125}
                ]
                """);

        assertEquals(
                new BigDecimal("35.13"),
                service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void variantPriceOverridesStandardPrice() {

        Product product = variantProduct("""
                [
                    {"packSize":"500 ML","price":45}
                ]
                """);

        assertEquals(
                new BigDecimal("45.00"),
                service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void doesNotFallBackToStandardPriceForMissingVariant() {

        Product product = variantProduct("""
                [
                    {"packSize":"1 L","price":65}
                ]
                """);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void rejectsDuplicateNormalizedVariantPackSizes() {

        Product product = variantProduct("""
                [
                    {"packSize":"500 ML","price":35},
                    {"label":"500ml","price":40}
                ]
                """);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{",
            "{}",
            "null",
            "[]",
            "[null]",
            "[123]",
            "[\"invalid\"]",
            "[] {}"
    })
    void rejectsInvalidVariantData(String variants) {

        Product product = variantProduct(variants);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "0",
            "-10",
            "0.001",
            "\"35\"",
            "true",
            "{}",
            "[]"
    })
    void rejectsInvalidVariantPrices(String price) {

        String variants =
                "[{\"packSize\":\"500 ML\",\"price\":"
                        + price + "}]";

        Product product = variantProduct(variants);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void rejectsMissingVariantPrice() {

        Product product = variantProduct("""
                [
                    {"packSize":"500 ML"}
                ]
                """);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void rejectsNonTextualVariantPackSize() {

        Product product = variantProduct("""
                [
                    {"packSize":500,"price":35}
                ]
                """);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resolveProductPrice(
                        product,
                        "500"
                )
        );
    }

    @Test
    void blankVariantDataUsesStandardPrice() {

        Product product = variantProduct(" ");

        assertEquals(
                new BigDecimal("30.00"),
                service.resolveProductPrice(
                        product,
                        "500 ML"
                )
        );
    }

    @Test
    void normalizationHandlesNullPackSize() {

        assertEquals(
                "",
                service.normalizePackSize(null)
        );
    }
}