package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ProductionMailSenderAuthenticationSecurityTest {

    private static final String PREFIX = "mail.smtp.";

    private JavaMailSenderImpl secureSender() {

        JavaMailSenderImpl sender = new JavaMailSenderImpl();

        sender.setProtocol("smtp");
        sender.setHost("smtp.example.invalid");
        sender.setPort(587);
        sender.setUsername("smtp-test-user");
        sender.setPassword("smtp-test-password");

        Properties properties = new Properties();

        properties.setProperty(PREFIX + "auth", "true");
        properties.setProperty(PREFIX + "ssl.enable", "false");
        properties.setProperty(PREFIX + "starttls.enable", "true");
        properties.setProperty(PREFIX + "starttls.required", "true");
        properties.setProperty(PREFIX + "ssl.checkserveridentity", "true");
        properties.setProperty(PREFIX + "ssl.protocols", "TLSv1.2 TLSv1.3");

        properties.setProperty(PREFIX + "connectiontimeout", "5000");
        properties.setProperty(PREFIX + "timeout", "5000");
        properties.setProperty(PREFIX + "writetimeout", "5000");

        properties.setProperty("mail.debug", "false");

        sender.setJavaMailProperties(properties);

        return sender;
    }

    @Test
    void shouldAcceptAuthenticatedMailSender() {

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(secureSender()));
    }

    @Test
    void shouldRejectDisabledAuthentication() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties()
                .setProperty(PREFIX + "auth", "false");

        assertRejected(sender, "requires authentication");
    }

    @Test
    void shouldRejectMissingAuthentication() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties()
                .remove(PREFIX + "auth");

        assertRejected(sender, "requires authentication");
    }

    @Test
    void shouldRejectInvalidAuthenticationValue() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties()
                .setProperty(PREFIX + "auth", "invalid");

        assertRejected(sender, PREFIX + "auth");
    }

    @Test
    void shouldRejectNonStringAuthenticationValue() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties()
                .put(PREFIX + "auth", Boolean.TRUE);

        assertRejected(sender, PREFIX + "auth");
    }

    @Test
    void shouldRejectMissingHost() {

        JavaMailSenderImpl sender = secureSender();

        sender.setHost(null);

        assertRejected(sender, "host");
    }

    @Test
    void shouldRejectMissingUsername() {

        JavaMailSenderImpl sender = secureSender();

        sender.setUsername(null);

        assertRejected(sender, "username");
    }

    @Test
    void shouldRejectMissingPassword() {

        JavaMailSenderImpl sender = secureSender();

        sender.setPassword(null);

        assertRejected(sender, "password");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "${UNDEFINED_SMTP_TEST_VALUE}"
    })
    void shouldRejectInvalidHost(String value) {

        JavaMailSenderImpl sender = secureSender();

        sender.setHost(value);

        assertRejected(sender, "host");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "${UNDEFINED_SMTP_TEST_VALUE}"
    })
    void shouldRejectInvalidUsername(String value) {

        JavaMailSenderImpl sender = secureSender();

        sender.setUsername(value);

        assertRejected(sender, "username");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "${UNDEFINED_SMTP_TEST_VALUE}"
    })
    void shouldRejectInvalidPassword(String value) {

        JavaMailSenderImpl sender = secureSender();

        sender.setPassword(value);

        assertRejected(sender, "password");
    }

    @ParameterizedTest
    @ValueSource(ints = {
            -1,
            0,
            65536
    })
    void shouldRejectInvalidPort(int port) {

        JavaMailSenderImpl sender = secureSender();

        sender.setPort(port);

        assertRejected(sender, "port");
    }

    @ParameterizedTest
    @ValueSource(ints = {
            1,
            587,
            65535
    })
    void shouldAcceptValidPort(int port) {

        JavaMailSenderImpl sender = secureSender();

        sender.setPort(port);

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @Test
    void shouldAcceptAuthenticatedImplicitTls() {

        JavaMailSenderImpl sender = secureSender();

        sender.setPort(465);

        sender.getJavaMailProperties()
                .setProperty(PREFIX + "ssl.enable", "true");

        sender.getJavaMailProperties()
                .setProperty(PREFIX + "starttls.enable", "false");

        sender.getJavaMailProperties()
                .setProperty(PREFIX + "starttls.required", "false");

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @Test
    void shouldNotExposeRejectedPassword() {

        JavaMailSenderImpl sender = secureSender();

        String sensitiveValue = "${SYNTHETIC_SENSITIVE_PASSWORD}";

        sender.setPassword(sensitiveValue);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));

        assertTrue(exception.getMessage().contains("password"));

        assertFalse(exception.getMessage().contains(sensitiveValue));
    }

    private void assertRejected(
            JavaMailSenderImpl sender,
            String expectedMessage) {

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));

        assertTrue(
                exception.getMessage().contains(expectedMessage),
                exception.getMessage());
    }
}
