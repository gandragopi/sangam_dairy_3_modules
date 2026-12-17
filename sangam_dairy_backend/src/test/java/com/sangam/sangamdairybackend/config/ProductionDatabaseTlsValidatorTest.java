package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ProductionDatabaseTlsValidatorTest {

    private static final String BASE_URL =
            "jdbc:postgresql://database.example.com:5432/sangam_customer";

    private static final String SECURE_URL =
            BASE_URL + "?sslmode=verify-full&gssencmode=disable";

    @ParameterizedTest
    @ValueSource(strings = {
            "sslmode=verify-full&gssencmode=disable",
            "sslmode=verify-full&gssencmode=disable&ssl=true",
            "sslmode=verify-full&gssencmode=disable",
            "sslmode=verify-full&gssencmode=disable&sslrootcert=/certificates/root.crt",
            "sslmode=verify-full&gssencmode=disable&connectTimeout=5",
            "sslmode=verify-full&gssencmode=disable&socketTimeout=10",
            "sslmode=verify-full&gssencmode=disable&ApplicationName=sangam-customer"
    })
    void acceptsSecureDatabaseConfiguration(String parameters) {

        assertDoesNotThrow(() ->
                ProductionDatabaseTlsValidator.validate(
                        BASE_URL + "?" + parameters
                )
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "jdbc:mysql://localhost:3306/database",
            "jdbc:postgresql:database",
            "jdbc:postgresql://database.example.com:5432/database",
            "jdbc:postgresql://database.example.com:5432/database?",
            "jdbc:postgresql://?sslmode=verify-full",
            "jdbc:postgresql://database.example.com?sslmode=verify-full",
            "jdbc:postgresql://user@database.example.com/database?sslmode=verify-full"
    })
    void rejectsMissingOrInvalidDatabaseUrls(String url) {

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDatabaseTlsValidator.validate(url)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "sslmode=disable",
            "sslmode=allow",
            "sslmode=prefer",
            "sslmode=require",
            "sslmode=verify-ca",
            "sslmode=",
            "ssl=true",
            "connectTimeout=5"
    })
    void rejectsMissingOrInsecureSslModes(String parameters) {

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDatabaseTlsValidator.validate(
                        BASE_URL + "?" + parameters
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "sslfactory=org.postgresql.ssl.NonValidatingFactory",
            "sslfactoryarg=insecure",
            "sslhostnameverifier=custom.Verifier",
            "sslpasswordcallback=custom.Callback",
            "sslpassword=example-password",
            "user=postgres",
            "password=example-password",
            "service=custom-service",
            "options=custom-options",
            "ssl=false",
            "ssl=",
            "gssencmode=require",
            "gssencmode=prefer",
            "sslrootcert=",
            "sslrootcert=%20",
            "sslmode=disable",
            "sslmode=verify-full&gssencmode=disable",
            "SSLMODE=disable",
            "%73slmode=disable",
            "%73slfactory=custom.Factory"
    })
    void rejectsUnsafeOrConflictingParameters(String parameter) {

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDatabaseTlsValidator.validate(
                        SECURE_URL + "&" + parameter
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "invalidParameter",
            "=value",
            "sslrootcert=%ZZ",
            "sslrootcert=%",
            "sslrootcert=%00",
            "sslrootcert=%0A",
            "sslrootcert=%0D",
            "%00=value",
            "%20=value",
            "",
            "&connectTimeout=5"
    })
    void rejectsMalformedParameters(String parameter) {

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDatabaseTlsValidator.validate(
                        SECURE_URL + "&" + parameter
                )
        );
    }

    @Test
    void rejectsDuplicateRootCertificateParameters() {

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDatabaseTlsValidator.validate(
                        SECURE_URL
                                + "&sslrootcert=/certificates/root.crt"
                                + "&sslrootcert=/certificates/other.crt"
                )
        );
    }

    @Test
    void validationErrorsDoNotExposeDatabaseCredentials() {

        String sensitiveValue = "sensitive-test-password";

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionDatabaseTlsValidator.validate(
                        SECURE_URL + "&password=" + sensitiveValue
                )
        );

        assertFalse(
                exception.getMessage().contains(sensitiveValue)
        );

        assertFalse(
                exception.getMessage().contains(BASE_URL)
        );
    }
}