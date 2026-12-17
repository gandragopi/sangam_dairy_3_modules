package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import jakarta.mail.MessagingException;

import static org.junit.jupiter.api.Assertions.*;

class CustomerMailConfigTest {

    private static final String PREFIX =
            "spring.mail.properties.mail.smtp.";

    private final MailConfig config = new MailConfig();

    private MockEnvironment secureEnvironment() {

        return new MockEnvironment()
                .withProperty("app.mail.enabled", "true")
                .withProperty("app.mail.from", "sender@example.invalid")
                .withProperty("spring.mail.protocol", "smtp")
                .withProperty("spring.mail.host", "smtp.example.invalid")
                .withProperty("spring.mail.port", "587")
                .withProperty("spring.mail.username", "test-user")
                .withProperty("spring.mail.password", "synthetic-test-password")
                .withProperty(PREFIX + "auth", "true")
                .withProperty(PREFIX + "starttls.enable", "true")
                .withProperty(PREFIX + "starttls.required", "true")
                .withProperty(PREFIX + "ssl.enable", "false")
                .withProperty(PREFIX + "ssl.checkserveridentity", "true")
                .withProperty(PREFIX + "ssl.protocols", "TLSv1.2 TLSv1.3")
                .withProperty(PREFIX + "connectiontimeout", "5000")
                .withProperty(PREFIX + "timeout", "5000")
                .withProperty(PREFIX + "writetimeout", "5000")
                .withProperty("spring.mail.properties.mail.debug", "false")
                .withProperty("spring.mail.properties.mail.debug.auth", "false");
    }

    @Test
    void createsSecureStartTlsMailSender() {

        JavaMailSenderImpl sender =
                (JavaMailSenderImpl) config.javaMailSender(
                        secureEnvironment());

        assertEquals("smtp", sender.getProtocol());
        assertEquals("smtp.example.invalid", sender.getHost());
        assertEquals(587, sender.getPort());
        assertEquals("test-user", sender.getUsername());
        assertEquals("UTF-8", sender.getDefaultEncoding());

        var properties = sender.getSession().getProperties();

        assertEquals("true",
                properties.getProperty("mail.smtp.auth"));

        assertEquals("true",
                properties.getProperty("mail.smtp.starttls.enable"));

        assertEquals("true",
                properties.getProperty("mail.smtp.starttls.required"));

        assertEquals("true",
                properties.getProperty("mail.smtp.ssl.checkserveridentity"));

        assertEquals("TLSv1.2 TLSv1.3",
                properties.getProperty("mail.smtp.ssl.protocols"));

        assertEquals("false",
                properties.getProperty("mail.debug"));

        assertFalse(sender.getSession().getDebug());

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @Test
    void createsSecureImplicitTlsMailSender() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty("spring.mail.port", "465");
        environment.setProperty(PREFIX + "ssl.enable", "true");
        environment.setProperty(PREFIX + "starttls.enable", "false");
        environment.setProperty(PREFIX + "starttls.required", "false");

        JavaMailSenderImpl sender =
                (JavaMailSenderImpl) config.javaMailSender(environment);

        assertEquals(465, sender.getPort());

        assertEquals("true",
                sender.getSession().getProperties()
                        .getProperty("mail.smtp.ssl.enable"));

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @Test
    void disabledMailDoesNotRequireCredentials() {

        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.mail.enabled", "false");

        assertDoesNotThrow(() ->
                config.javaMailSender(environment));
    }

    @Test
    void disabledMailRejectsConnection() {

        JavaMailSenderImpl sender =
                (JavaMailSenderImpl) config.javaMailSender(
                        new MockEnvironment());

        MessagingException exception = assertThrows(
                MessagingException.class,
                sender::testConnection);

        assertEquals(
                "Email delivery is disabled",
                exception.getMessage());
    }

    @Test
    void disabledMailRejectsSendingMessages() {

        var sender = config.javaMailSender(
                new MockEnvironment());

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom("sender@example.invalid");
        message.setTo("customer@example.invalid");
        message.setSubject("Test");
        message.setText("Synthetic test message");

        assertThrows(
                MailException.class,
                () -> sender.send(message));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "spring.mail.host",
            "spring.mail.username",
            "spring.mail.password",
            "app.mail.from"
    })
    void rejectsMissingRequiredConfiguration(String property) {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(property, "");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsDisabledAuthentication() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(PREFIX + "auth", "false");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsUnencryptedSmtp() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(PREFIX + "starttls.enable", "false");
        environment.setProperty(PREFIX + "starttls.required", "false");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsDisabledHostnameVerification() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(
                PREFIX + "ssl.checkserveridentity", "false");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsWildcardCertificateTrust() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(PREFIX + "ssl.trust", "*");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsLegacyTlsProtocol() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(
                PREFIX + "ssl.protocols", "TLSv1");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsUnboundedConnectionTimeout() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(
                PREFIX + "connectiontimeout", "0");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }

    @Test
    void rejectsInvalidSenderAddress() {

        MockEnvironment environment = secureEnvironment();

        environment.setProperty(
                "app.mail.from", "invalid-email");

        assertThrows(
                IllegalStateException.class,
                () -> config.javaMailSender(environment));
    }
}