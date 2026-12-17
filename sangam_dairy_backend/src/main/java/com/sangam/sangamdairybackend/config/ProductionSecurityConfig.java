package com.sangam.sangamdairybackend.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

@Configuration
@Profile("prod")
public class ProductionSecurityConfig {

    @Bean
    public static BeanFactoryPostProcessor productionSecurityValidator(
            Environment environment) {

        return beanFactory -> validate(environment);
    }

    static void validate(Environment environment) {

        ProductionSmtpSecurityValidator.validate(environment);

        String[] profiles = environment.getActiveProfiles();

        if (profiles.length != 1 || !"prod".equals(profiles[0])) {
            throw new IllegalStateException(
                    "Production must run with the prod profile only");
        }

        // PostgreSQL security

        ProductionDatabaseTlsValidator.validate(
                requireValue(environment, "spring.datasource.url"));

        String username = requireValue(
                environment, "spring.datasource.username");

        if ("postgres".equalsIgnoreCase(username.trim())) {
            throw new IllegalStateException(
                    "Production must not use the default PostgreSQL administrator");
        }

        requireValue(environment, "spring.datasource.password");

        ProductionDataSourceSecurityValidator.validate(environment);

        // JWT and OTP secret security

        byte[] customerSecret = validateSecret(
                environment, "customer.service-jwt.secret");

        byte[] internalSecret = validateSecret(
                environment, "INTERNAL_SERVICE_JWT_SECRET");

        byte[] supportSecret = validateSecret(
                environment, "support.service-jwt.secret");

        byte[] otpSecret = validateSecret(
                environment, "app.customer.otp.secret");

        try {

            if (Arrays.equals(customerSecret, internalSecret)
                    || Arrays.equals(customerSecret, supportSecret)
                    || Arrays.equals(customerSecret, otpSecret)
                    || Arrays.equals(internalSecret, supportSecret)
                    || Arrays.equals(internalSecret, otpSecret)
                    || Arrays.equals(supportSecret, otpSecret)) {

                throw new IllegalStateException(
                        "Customer, Internal, Support and OTP secrets must be different");
            }

        } finally {

            Arrays.fill(customerSecret, (byte) 0);
            Arrays.fill(internalSecret, (byte) 0);
            Arrays.fill(supportSecret, (byte) 0);
            Arrays.fill(otpSecret, (byte) 0);
        }


        // Admin Backend service authentication compatibility

        requireSetting(environment,
                "support.service-jwt.issuer",
                "sangam-dairy-admin");

        requireSetting(environment,
                "support.service-jwt.audience",
                "sangam-dairy-customer");

        requireSetting(environment,
                "support.service-jwt.subject",
                "admin-backend");

        requireSetting(environment,
                "support.service-jwt.scope",
                "support:internal");

        requireSetting(environment,
                "support.service-jwt.max-lifetime-seconds",
                "300");

        // HTTPS security

        requireSetting(environment, "server.ssl.enabled", "true");

        requireValue(environment, "server.ssl.key-store");
        requireValue(environment, "server.ssl.key-store-password");

        requireSetting(environment,
                "server.ssl.key-store-type", "PKCS12");

        requireSetting(environment,
                "server.ssl.protocol", "TLS");

        validateTlsProtocols(environment);

        requireSetting(environment,
                "server.forward-headers-strategy", "none");

        // Database schema security

        requireSetting(environment,
                "spring.jpa.hibernate.ddl-auto", "validate");

        requireSetting(environment,
                "spring.jpa.open-in-view", "false");

        requireSetting(environment,
                "spring.flyway.enabled", "true");

        requireSetting(environment,
                "spring.flyway.locations", "classpath:db/migration");

        requireSetting(environment,
                "spring.flyway.clean-disabled", "true");

        requireSetting(environment,
                "spring.flyway.validate-on-migrate", "true");

        requireSetting(environment,
                "spring.flyway.baseline-on-migrate", "false");

        requireSetting(environment,
                "spring.flyway.out-of-order", "false");

        requireSetting(environment,
                "spring.sql.init.mode", "never");

        // SQL logging security

        requireSetting(environment,
                "spring.jpa.show-sql", "false");

        requireSetting(environment,
                "spring.jpa.properties.hibernate.format_sql", "false");

        requireSetting(environment,
                "logging.level.org.hibernate.SQL", "OFF");

        requireSetting(environment,
                "logging.level.org.hibernate.orm.jdbc.bind", "OFF");

        requireSetting(environment,
                "logging.level.org.hibernate.orm.jdbc.extract", "OFF");

        // Production error handling

        requireSetting(environment,
                "server.error.include-message", "never");

        requireSetting(environment,
                "server.error.include-stacktrace", "never");

        requireSetting(environment,
                "server.error.include-exception", "false");

        requireSetting(environment,
                "server.error.include-binding-errors", "never");

        requireSetting(environment,
                "spring.mvc.log-request-details", "false");

        // Disable development features

        requireSetting(environment,
                "spring.devtools.restart.enabled", "false");

        requireSetting(environment,
                "spring.devtools.livereload.enabled", "false");

        requireSetting(environment,
                "spring.h2.console.enabled", "false");

        requireSetting(environment,
                "app.seed.products.enabled", "false");

        // Mail debug logging must remain disabled

        requireSetting(environment,
                "spring.mail.properties.mail.debug", "false");

        requireSetting(environment,
                "spring.mail.properties.mail.debug.auth", "false");
    }

    private static void validateTlsProtocols(
            Environment environment) {

        String configured = requireValue(
                environment, "server.ssl.enabled-protocols");

        Set<String> protocols = new HashSet<>();

        for (String protocol : configured.split(",", -1)) {

            String value = protocol.trim();

            if (!"TLSv1.2".equals(value)
                    && !"TLSv1.3".equals(value)) {

                throw new IllegalStateException(
                        "Production permits only TLS 1.2 and TLS 1.3");
            }

            if (!protocols.add(value)) {
                throw new IllegalStateException(
                        "Duplicate production TLS protocol");
            }
        }

        if (protocols.isEmpty()) {
            throw new IllegalStateException(
                    "Production TLS protocols are required");
        }
    }

    private static String requireValue(
            Environment environment,
            String property) {

        String value;

        try {
            value = environment.getProperty(property);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Missing production configuration: " + property);
        }

        if (value == null
                || value.isBlank()
                || value.contains("${")) {

            throw new IllegalStateException(
                    "Missing production configuration: " + property);
        }

        return value;
    }

    private static byte[] validateSecret(
            Environment environment,
            String property) {

        String value = requireValue(environment, property);

        byte[] decoded;

        try {
            decoded = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Invalid Base64 secret configuration: " + property);
        }

        if (decoded.length < 32) {
            throw new IllegalStateException(
                    "Production secret must contain at least 32 bytes: "
                            + property);
        }

        return decoded;
    }

    private static void requireSetting(
            Environment environment,
            String property,
            String expected) {

        String actual = requireValue(environment, property);

        if (!expected.equalsIgnoreCase(actual)) {
            throw new IllegalStateException(
                    "Production configuration must set "
                            + property + " to " + expected);
        }
    }
}