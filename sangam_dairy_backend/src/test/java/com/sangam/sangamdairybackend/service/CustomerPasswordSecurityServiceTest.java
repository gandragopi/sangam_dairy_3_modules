package com.sangam.sangamdairybackend.service;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class CustomerPasswordSecurityServiceTest {

    private static final CustomerPasswordSecurityService service =
            new CustomerPasswordSecurityService();

    private static final String PASSWORD =
            "SecureCustomerPassword@2026";

    private static final String HASH =
            service.encodeNewPassword(PASSWORD);

    @Test
    void validPasswordIsAccepted() {

        assertDoesNotThrow(() ->
                service.validateNewPassword(PASSWORD)
        );
    }

    @Test
    void nullPasswordIsRejected() {

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword(null)
        );
    }

    @Test
    void emptyPasswordIsRejected() {

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword("")
        );
    }

    @Test
    void blankPasswordIsRejected() {

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword(" ".repeat(12))
        );
    }

    @Test
    void shortPasswordIsRejected() {

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword("a".repeat(11))
        );
    }

    @Test
    void twelveCharacterPasswordIsAccepted() {

        assertDoesNotThrow(() ->
                service.validateNewPassword("a".repeat(12))
        );
    }

    @Test
    void seventyTwoBytePasswordIsAccepted() {

        assertDoesNotThrow(() ->
                service.validateNewPassword("a".repeat(72))
        );
    }

    @Test
    void seventyThreeBytePasswordIsRejected() {

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword("a".repeat(73))
        );
    }

    @Test
    void multibytePasswordWithinLimitIsAccepted() {

        String password = "\u00E9".repeat(36);

        assertDoesNotThrow(() ->
                service.validateNewPassword(password)
        );

        assertTrue(service.isValidLoginPassword(password));
    }

    @Test
    void multibytePasswordExceedingLimitIsRejected() {

        String password = "\u00E9".repeat(37);

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword(password)
        );

        assertFalse(service.isValidLoginPassword(password));
    }

    @Test
    void malformedUnicodeIsRejected() {

        String password = "ValidPassword" + (char) 0xD800;

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword(password)
        );

        assertFalse(service.isValidLoginPassword(password));
    }

    @Test
    void controlCharactersAreRejected() {

        String password = PASSWORD + "\n";

        assertThrows(
                ResponseStatusException.class,
                () -> service.validateNewPassword(password)
        );

        assertFalse(service.isValidLoginPassword(password));
    }

    @Test
    void newPasswordUsesBcryptStrengthTwelve() {

        assertTrue(
                HASH.matches(
                        "^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$"
                )
        );

        assertNotEquals(PASSWORD, HASH);
    }

    @Test
    void repeatedEncodingUsesDifferentSalts() {

        String anotherHash =
                service.encodeNewPassword(PASSWORD);

        assertNotEquals(HASH, anotherHash);

        assertTrue(service.matches(PASSWORD, anotherHash));
    }

    @Test
    void correctPasswordMatches() {

        assertTrue(service.matches(PASSWORD, HASH));
    }

    @Test
    void incorrectPasswordDoesNotMatch() {

        assertFalse(
                service.matches("IncorrectPassword@2026", HASH)
        );
    }

    @Test
    void plaintextStoredPasswordIsRejected() {

        assertFalse(service.matches(PASSWORD, PASSWORD));
    }

    @Test
    void nullStoredPasswordIsRejected() {

        assertFalse(service.matches(PASSWORD, null));
    }

    @Test
    void malformedStoredHashIsRejected() {

        assertFalse(
                service.matches(PASSWORD, "$2a$12$invalid")
        );
    }

    @Test
    void bcryptStrengthTenIsSupported() {

        String legacyHash =
                new BCryptPasswordEncoder(10)
                        .encode(PASSWORD);

        assertTrue(
                service.isSupportedPasswordHash(legacyHash)
        );

        assertTrue(service.matches(PASSWORD, legacyHash));
    }

    @Test
    void bcryptStrengthElevenIsSupported() {

        String legacyHash =
                new BCryptPasswordEncoder(11)
                        .encode(PASSWORD);

        assertTrue(
                service.isSupportedPasswordHash(legacyHash)
        );

        assertTrue(service.matches(PASSWORD, legacyHash));
    }

    @Test
    void bcryptStrengthBelowTenIsRejected() {

        String unsupportedHash =
                HASH.substring(0, 4)
                        + "09"
                        + HASH.substring(6);

        assertFalse(
                service.isSupportedPasswordHash(unsupportedHash)
        );

        assertFalse(
                service.matches(PASSWORD, unsupportedHash)
        );
    }

    @Test
    void excessiveBcryptStrengthIsRejected() {

        String unsupportedHash =
                HASH.substring(0, 4)
                        + "31"
                        + HASH.substring(6);

        assertFalse(
                service.isSupportedPasswordHash(unsupportedHash)
        );

        assertFalse(
                service.matches(PASSWORD, unsupportedHash)
        );
    }

    @Test
    void unsupportedBcryptVersionIsRejected() {

        String unsupportedHash =
                "$2x$" + HASH.substring(4);

        assertFalse(
                service.isSupportedPasswordHash(unsupportedHash)
        );
    }

    @Test
    void passwordsAreNotTrimmed() {

        String passwordWithSpaces =
                " " + PASSWORD + " ";

        String encoded =
                service.encodeNewPassword(passwordWithSpaces);

        assertTrue(
                service.matches(passwordWithSpaces, encoded)
        );

        assertFalse(
                service.matches(PASSWORD, encoded)
        );
    }

    @Test
    void nullLoginPasswordIsRejected() {

        assertFalse(service.isValidLoginPassword(null));

        assertFalse(service.matches(null, HASH));
    }

    @Test
    void emptyLoginPasswordIsRejected() {

        assertFalse(service.isValidLoginPassword(""));

        assertFalse(service.matches("", HASH));
    }

    @Test
    void oversizedLoginPasswordIsRejected() {

        String oversized = "a".repeat(73);

        assertFalse(service.isValidLoginPassword(oversized));

        assertFalse(service.matches(oversized, HASH));
    }

    @Test
    void shorterLegacyPasswordCanStillBeVerified() {

        String legacyPassword = "Legacy123";

        String legacyHash =
                new BCryptPasswordEncoder(10)
                        .encode(legacyPassword);

        assertTrue(
                service.matches(legacyPassword, legacyHash)
        );
    }

    @Test
    void dummyVerificationHandlesValidPassword() {

        assertDoesNotThrow(() ->
                service.performDummyVerification(PASSWORD)
        );
    }

    @Test
    void dummyVerificationHandlesNullPassword() {

        assertDoesNotThrow(() ->
                service.performDummyVerification(null)
        );
    }

    @Test
    void dummyVerificationHandlesOversizedPassword() {

        assertDoesNotThrow(() ->
                service.performDummyVerification(
                        "a".repeat(1000)
                )
        );
    }
}
