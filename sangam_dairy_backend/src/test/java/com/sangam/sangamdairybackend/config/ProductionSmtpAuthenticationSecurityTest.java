package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class ProductionSmtpAuthenticationSecurityTest {

    private static final String PREFIX =
            "spring.mail.properties.mail.smtp.";

    private MockEnvironment secureEnvironment() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("prod");

        environment.setProperty("app.mail.enabled", "true");
        environment.setProperty("app.mail.from", "admin@example.invalid");

        environment.setProperty("spring.mail.protocol", "smtp");
        environment.setProperty("spring.mail.host", "smtp.example.invalid");
        environment.setProperty("spring.mail.port", "587");
        environment.setProperty("spring.mail.username", "smtp-test-user");
        environment.setProperty("spring.mail.password", "smtp-test-password");

        environment.setProperty(PREFIX + "auth", "true");
        environment.setProperty(PREFIX + "ssl.enable", "false");
        environment.setProperty(PREFIX + "starttls.enable", "true");
        environment.setProperty(PREFIX + "starttls.required", "true");
        environment.setProperty(PREFIX + "ssl.checkserveridentity", "true");
        environment.setProperty(PREFIX + "ssl.protocols", "TLSv1.2 TLSv1.3");

        environment.setProperty(PREFIX + "connectiontimeout", "5000");
        environment.setProperty(PREFIX + "timeout", "5000");
        environment.setProperty(PREFIX + "writetimeout", "5000");

        return environment;
    }

    @Test
    void shouldAcceptSecureAuthenticatedSmtp() {

        assertDoesNotThrow(() ->
                ProductionSmtpSecurityValidator.validate(
                        secureEnvironment()));
    }

    @Test
    void shouldRejectDisabledAuthentication() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(PREFIX + "auth", "false");

        assertRejected(environment, "requires authentication");
    }

    @Test
    void shouldRejectMissingAuthentication() {

        MockEnvironment environment = secureEnvironment();

        org.springframework.core.env.MapPropertySource source =
                (org.springframework.core.env.MapPropertySource)
                        environment.getPropertySources().get("mockProperties");

        assertNotNull(source);

        source.getSource().remove(PREFIX + "auth");

        assertRejected(environment, "requires authentication");
    }

    @Test
    void shouldRejectInvalidAuthenticationValue() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(PREFIX + "auth", "invalid");

        assertRejected(environment, PREFIX + "auth");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "spring.mail.host",
            "spring.mail.username",
            "spring.mail.password",
            "app.mail.from"
    })
    void shouldRejectBlankRequiredConfiguration(String property) {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(property, " ");

        assertRejected(environment, property);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "spring.mail.host",
            "spring.mail.username",
            "spring.mail.password",
            "app.mail.from"
    })
    void shouldRejectUnresolvedConfiguration(String property) {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(
                property, "${UNDEFINED_SMTP_TEST_VALUE}");

        assertRejected(environment, property);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0",
            "-1",
            "65536",
            "invalid",
            ""
    })
    void shouldRejectInvalidPort(String port) {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty("spring.mail.port", port);

        assertRejected(environment, "SMTP port");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "invalid-email",
            "admin@",
            "@example.invalid",
            "Admin <admin@example.invalid>",
            "admin@example.invalid,other@example.invalid",
            " admin@example.invalid",
            "admin@example.invalid ",
            "admin@example.invalid\r\nBcc: other@example.invalid"
    })
    void shouldRejectInvalidSenderAddress(String address) {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty("app.mail.from", address);

        assertRejected(environment, "Invalid production SMTP sender address");
    }

    @Test
    void shouldNotExposeInvalidSenderAddress() {

        MockEnvironment environment = secureEnvironment();

        String sensitiveValue = "synthetic-sensitive-sender-value";

        environment.setProperty("app.mail.from", sensitiveValue);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionSmtpSecurityValidator.validate(environment));

        assertFalse(exception.getMessage().contains(sensitiveValue));
    }

    @Test
    void shouldAllowDisabledEmailWithoutCredentials() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("prod");

        environment.setProperty("app.mail.enabled", "false");

        assertDoesNotThrow(() ->
                ProductionSmtpSecurityValidator.validate(environment));
    }

    private void assertRejected(
            MockEnvironment environment,
            String expectedMessage) {

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionSmtpSecurityValidator.validate(environment));

        assertTrue(
                exception.getMessage().contains(expectedMessage),
                exception.getMessage());
    }
}