package com.sangam.sangamdairybackend.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProductIdentityTest {

    @Test
    void normalizesProductName() {
        assertEquals(
                "Full Cream Milk",
                ProductIdentity.normalizeName(" Full Cream Milk "));
    }

    @Test
    void normalizesProductCategory() {
        assertEquals(
                "Dairy",
                ProductIdentity.normalizeCategory(" Dairy "));
    }

    @Test
    void rejectsNullProductName() {
        assertNull(ProductIdentity.normalizeName(null));
    }

    @Test
    void rejectsBlankProductName() {
        assertNull(ProductIdentity.normalizeName("   "));
    }

    @Test
    void rejectsNullCategory() {
        assertNull(ProductIdentity.normalizeCategory(null));
    }

    @Test
    void rejectsBlankCategory() {
        assertNull(ProductIdentity.normalizeCategory("   "));
    }

    @Test
    void normalizesNullPackSize() {
        assertEquals("", ProductIdentity.normalizePackSize(null));
    }

    @Test
    void normalizesBlankPackSize() {
        assertEquals("", ProductIdentity.normalizePackSize("   "));
    }

    @Test
    void trimsPackSize() {
        assertEquals(
                "500 ML",
                ProductIdentity.normalizePackSize(" 500 ML "));
    }

    @Test
    void preservesDisplayCapitalization() {
        assertEquals(
                "Full Cream Milk",
                ProductIdentity.normalizeName("Full Cream Milk"));
    }    @Test
    void trimsTabsFromProductName() {
        assertEquals(
                "Milk",
                ProductIdentity.normalizeName("\tMilk\t"));
    }

    @Test
    void trimsLineBreaksFromCategory() {
        assertEquals(
                "Dairy",
                ProductIdentity.normalizeCategory("\r\nDairy\n"));
    }

    @Test
    void trimsMixedWhitespaceFromPackSize() {
        assertEquals(
                "500 ML",
                ProductIdentity.normalizePackSize(" \t500 ML\r\n "));
    }

    @Test
    void normalizesWhitespaceOnlyPackSize() {
        assertEquals(
                "",
                ProductIdentity.normalizePackSize(" \t\r\n\f"));
    }

    @Test
    void rejectsWhitespaceOnlyProductName() {
        assertNull(
                ProductIdentity.normalizeName(" \t\r\n\f"));
    }

    @Test
    void preservesInternalWhitespace() {
        assertEquals(
                "Full Cream Milk",
                ProductIdentity.normalizeName(" Full Cream Milk "));
    }
}
