package com.sangam.sangamdairybackend.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class CustomerMobileNumberUtilTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "9876543210",
            "+919876543210",
            "919876543210",
            " 9876543210 "
    })
    void normalizesValidMobileNumbers(String input) {

        assertEquals(
                "+919876543210",
                CustomerMobileNumberUtil.normalize(input)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "6123456789",
            "7123456789",
            "8123456789",
            "9123456789"
    })
    void acceptsValidStartingDigits(String input) {

        assertEquals(
                "+91" + input,
                CustomerMobileNumberUtil.normalize(input)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "9876543210",
            "+919876543210",
            "919876543210"
    })
    void convertsToLocalNumber(String input) {

        assertEquals(
                "9876543210",
                CustomerMobileNumberUtil.toLocalNumber(input)
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "1234567890",
            "5876543210",
            "987654321",
            "98765432101",
            "+449876543210",
            "+91987654321",
            "+910987654321",
            "09876543210",
            "98765 43210",
            "98765-43210",
            "abcdefghij",
            "987654321a",
            "++919876543210",
            "9876543210\n",
            "\t9876543210",
            "99999999999999999999999999"
    })
    void rejectsInvalidMobileNumbers(String input) {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> CustomerMobileNumberUtil.normalize(input)
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );
    }

    @Test
    void normalizationIsIdempotent() {

        String normalized =
                CustomerMobileNumberUtil.normalize("9876543210");

        assertEquals(
                normalized,
                CustomerMobileNumberUtil.normalize(normalized)
        );
    }

    @Test
    void invalidNumberIsNotIncludedInErrorMessage() {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> CustomerMobileNumberUtil.normalize("1234567890")
                );

        assertFalse(
                exception.getMessage().contains("1234567890")
        );
    }
}