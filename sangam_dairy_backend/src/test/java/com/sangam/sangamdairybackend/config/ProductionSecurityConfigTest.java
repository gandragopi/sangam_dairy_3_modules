package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.mock.env.MockEnvironment;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ProductionSecurityConfigTest {

    private static String testSecret(byte value) {

        byte[] bytes = new byte[32];

        Arrays.fill(bytes, value);

        return Base64.getEncoder().encodeToString(bytes);
    }

    private MockEnvironment validEnvironment() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("prod");

        return environment

                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://database.example.com:5432/sangam_customer?sslmode=verify-full&gssencmode=disable")

                .withProperty(
                        "spring.datasource.username",
                        "customer_app_user")

                .withProperty(
                        "spring.datasource.password",
                        "test-only-password")

                .withProperty(
                        "spring.datasource.driver-class-name",
                        "org.postgresql.Driver")

                .withProperty(
                        "customer.service-jwt.secret",
                        testSecret((byte) 1))

                .withProperty(
                        "INTERNAL_SERVICE_JWT_SECRET",
                        testSecret((byte) 2))

                .withProperty(
                        "support.service-jwt.secret",
                        testSecret((byte) 3))

                .withProperty(
                        "app.customer.otp.secret",
                        testSecret((byte) 4))

                .withProperty(
                        "support.service-jwt.issuer",
                        "sangam-dairy-admin")

                .withProperty(
                        "support.service-jwt.audience",
                        "sangam-dairy-customer")

                .withProperty(
                        "support.service-jwt.subject",
                        "admin-backend")

                .withProperty(
                        "support.service-jwt.scope",
                        "support:internal")

                .withProperty(
                        "support.service-jwt.max-lifetime-seconds",
                        "300")

                .withProperty("server.ssl.enabled", "true")
                .withProperty("server.ssl.key-store", "file:/test/customer.p12")
                .withProperty("server.ssl.key-store-password", "test-only-password")
                .withProperty("server.ssl.key-store-type", "PKCS12")
                .withProperty("server.ssl.protocol", "TLS")
                .withProperty("server.ssl.enabled-protocols", "TLSv1.2,TLSv1.3")
                .withProperty("server.forward-headers-strategy", "none")

                .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
                .withProperty("spring.jpa.open-in-view", "false")
                .withProperty("spring.flyway.enabled", "true")
                .withProperty("spring.flyway.locations", "classpath:db/migration")
                .withProperty("spring.flyway.clean-disabled", "true")
                .withProperty("spring.flyway.validate-on-migrate", "true")
                .withProperty("spring.flyway.baseline-on-migrate", "false")
                .withProperty("spring.flyway.out-of-order", "false")
                .withProperty("spring.sql.init.mode", "never")

                .withProperty("spring.jpa.show-sql", "false")
                .withProperty("spring.jpa.properties.hibernate.format_sql", "false")
                .withProperty("logging.level.org.hibernate.SQL", "OFF")
                .withProperty("logging.level.org.hibernate.orm.jdbc.bind", "OFF")
                .withProperty("logging.level.org.hibernate.orm.jdbc.extract", "OFF")

                .withProperty("server.error.include-message", "never")
                .withProperty("server.error.include-stacktrace", "never")
                .withProperty("server.error.include-exception", "false")
                .withProperty("server.error.include-binding-errors", "never")
                .withProperty("spring.mvc.log-request-details", "false")

                .withProperty("spring.devtools.restart.enabled", "false")
                .withProperty("spring.devtools.livereload.enabled", "false")
                .withProperty("spring.h2.console.enabled", "false")
                .withProperty("app.seed.products.enabled", "false")

                .withProperty("spring.mail.properties.mail.debug", "false")
                .withProperty("spring.mail.properties.mail.debug.auth", "false");
    }

    @Test
    void acceptsSecureProductionConfiguration() {

        assertDoesNotThrow(() ->
                ProductionSecurityConfig.validate(validEnvironment()));
    }

    @ParameterizedTest
    @CsvSource({
        "server.ssl.enabled,false",
        "server.ssl.key-store-type,JKS",
        "server.ssl.protocol,SSL",
        "server.forward-headers-strategy,framework",
        "server.forward-headers-strategy,native",

        "spring.datasource.username,postgres",
        "spring.datasource.username,POSTGRES",

        "spring.jpa.hibernate.ddl-auto,update",
        "spring.jpa.hibernate.ddl-auto,create",
        "spring.jpa.hibernate.ddl-auto,create-drop",
        "spring.jpa.hibernate.ddl-auto,none",
        "spring.jpa.open-in-view,true",

        "spring.flyway.enabled,false",
        "spring.flyway.locations,filesystem:/unsafe",
        "spring.flyway.clean-disabled,false",
        "spring.flyway.validate-on-migrate,false",
        "spring.flyway.baseline-on-migrate,true",
        "spring.flyway.out-of-order,true",
        "spring.sql.init.mode,always",

        "spring.jpa.show-sql,true",
        "spring.jpa.properties.hibernate.format_sql,true",
        "logging.level.org.hibernate.SQL,DEBUG",
        "logging.level.org.hibernate.orm.jdbc.bind,TRACE",
        "logging.level.org.hibernate.orm.jdbc.extract,TRACE",

        "server.error.include-message,always",
        "server.error.include-stacktrace,always",
        "server.error.include-exception,true",
        "server.error.include-binding-errors,always",
        "spring.mvc.log-request-details,true",

        "spring.devtools.restart.enabled,true",
        "spring.devtools.livereload.enabled,true",
        "spring.h2.console.enabled,true",
        "app.seed.products.enabled,true",

        "spring.mail.properties.mail.debug,true",
        "spring.mail.properties.mail.debug.auth,true",

        "support.service-jwt.issuer,unknown-service",
        "support.service-jwt.audience,unknown-audience",
        "support.service-jwt.subject,unknown-subject",
        "support.service-jwt.scope,unknown-scope",
        "support.service-jwt.max-lifetime-seconds,600"
    })
    void rejectsInsecureProductionSettings(
            String property,
            String value) {

        MockEnvironment environment = validEnvironment()
                .withProperty(property, value);

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "spring.datasource.url",
        "spring.datasource.username",
        "spring.datasource.password",
        "customer.service-jwt.secret",
        "INTERNAL_SERVICE_JWT_SECRET",
        "support.service-jwt.secret",
        "app.customer.otp.secret",
        "server.ssl.key-store",
        "server.ssl.key-store-password",
        "server.ssl.enabled-protocols"
    })
    void rejectsBlankRequiredConfiguration(String property) {

        MockEnvironment environment = validEnvironment()
                .withProperty(property, "");

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "customer.service-jwt.secret",
        "INTERNAL_SERVICE_JWT_SECRET",
        "support.service-jwt.secret",
        "app.customer.otp.secret"
    })
    void rejectsInvalidBase64Secrets(String property) {

        MockEnvironment environment = validEnvironment()
                .withProperty(property, "invalid-base64!!!");

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "customer.service-jwt.secret",
        "INTERNAL_SERVICE_JWT_SECRET",
        "support.service-jwt.secret",
        "app.customer.otp.secret"
    })
    void rejectsShortSecuritySecrets(String property) {

        String shortSecret = Base64.getEncoder()
                .encodeToString(new byte[16]);

        MockEnvironment environment = validEnvironment()
                .withProperty(property, shortSecret);

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @CsvSource({
        "customer.service-jwt.secret,INTERNAL_SERVICE_JWT_SECRET",
        "customer.service-jwt.secret,support.service-jwt.secret",
        "INTERNAL_SERVICE_JWT_SECRET,support.service-jwt.secret",
        "customer.service-jwt.secret,app.customer.otp.secret",
        "INTERNAL_SERVICE_JWT_SECRET,app.customer.otp.secret",
        "support.service-jwt.secret,app.customer.otp.secret"
    })
    void rejectsSharedSecuritySecrets(
            String firstProperty,
            String secondProperty) {

        MockEnvironment environment = validEnvironment();

        environment.setProperty(
                secondProperty,
                environment.getRequiredProperty(firstProperty));

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "TLSv1",
        "TLSv1.1",
        "SSLv3",
        "TLSv1.2,TLSv1.1",
        "TLSv1.2,TLSv1.2",
        "TLSv1.3,",
        ",TLSv1.3"
    })
    void rejectsUnsafeTlsProtocols(String protocols) {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "server.ssl.enabled-protocols",
                        protocols);

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "TLSv1.2",
        "TLSv1.3",
        "TLSv1.2,TLSv1.3"
    })
    void acceptsSecureTlsProtocols(String protocols) {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "server.ssl.enabled-protocols",
                        protocols);

        assertDoesNotThrow(() ->
                ProductionSecurityConfig.validate(environment));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "dev"})
    void rejectsMixedProductionProfiles(String additionalProfile) {

        MockEnvironment environment = validEnvironment();

        environment.setActiveProfiles("prod", additionalProfile);

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @Test
    void rejectsInsecurePostgresqlConnection() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://database.example.com:5432/customer?sslmode=require");

        assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));
    }

    @Test
    void validationErrorDoesNotExposeSecret() {

        String sensitiveValue = "sensitive-test-secret!!!";

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "customer.service-jwt.secret",
                        sensitiveValue);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionSecurityConfig.validate(environment));

        assertFalse(exception.getMessage().contains(sensitiveValue));
    }

    @Test
    void activatesProductionValidatorInProdProfile() {

        try (var context = new AnnotationConfigApplicationContext()) {

            context.setEnvironment(validEnvironment());

            context.register(ProductionSecurityConfig.class);

            assertDoesNotThrow(context::refresh);

            assertTrue(
                    context.containsBean("productionSecurityValidator"));
        }
    }

    @Test
    void rejectsInsecureConfigurationDuringContextStartup() {

        MockEnvironment environment = validEnvironment()
                .withProperty("server.ssl.enabled", "false");

        try (var context = new AnnotationConfigApplicationContext()) {

            context.setEnvironment(environment);

            context.register(ProductionSecurityConfig.class);

            RuntimeException failure = assertThrows(
                    RuntimeException.class,
                    context::refresh);

            Throwable cause = failure;

            boolean expectedFailure = false;

            while (cause != null) {

                if (cause instanceof IllegalStateException
                        && cause.getMessage() != null
                        && cause.getMessage().contains("server.ssl.enabled")) {

                    expectedFailure = true;
                    break;
                }

                cause = cause.getCause();
            }

            assertTrue(
                    expectedFailure,
                    "Expected production HTTPS validation failure");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test"})
    void doesNotActivateProductionValidatorOutsideProd(String profile) {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles(profile);

        try (var context = new AnnotationConfigApplicationContext()) {

            context.setEnvironment(environment);

            context.register(ProductionSecurityConfig.class);

            context.refresh();

            assertFalse(
                    context.containsBean("productionSecurityValidator"));
        }
    }
}