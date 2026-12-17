package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;

import javax.net.ssl.SSLSocketFactory;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ProductionMailSenderSecurityConfigTest {

    private static final String PREFIX = "mail.smtp.";

    @Test
    void shouldAcceptMandatoryStartTls() {

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(
                                secureSender()));
    }

    @Test
    void shouldAcceptImplicitTls() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.enable", "true");
        set(sender, PREFIX + "starttls.enable", "false");
        set(sender, PREFIX + "starttls.required", "false");

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @Test
    void shouldRejectUnencryptedSmtp() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "starttls.enable", "false");
        set(sender, PREFIX + "starttls.required", "false");

        assertRejected(sender, "mandatory STARTTLS");
    }

    @Test
    void shouldRejectOptionalStartTls() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "starttls.required", "false");

        assertRejected(sender, "mandatory STARTTLS");
    }

    @Test
    void shouldRejectDisabledHostnameVerification() {

        JavaMailSenderImpl sender = secureSender();

        set(sender,
                PREFIX + "ssl.checkserveridentity",
                "false");

        assertRejected(sender, "hostname verification");
    }

    @Test
    void shouldRejectMissingHostnameVerification() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties().remove(
                PREFIX + "ssl.checkserveridentity");

        assertRejected(sender, "hostname verification");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "mail.smtp.ssl.trust",
            "mail.smtp.ssl.socketFactory",
            "mail.smtp.ssl.socketFactory.class",
            "mail.smtp.socketFactory",
            "mail.smtp.socketFactory.class"
    })
    void shouldRejectUnsafeTrustConfiguration(
            String property) {

        JavaMailSenderImpl sender = secureSender();

        set(sender, property, "*");

        assertRejected(sender, property);
    }

    @Test
    void shouldRejectCustomSocketFactoryObject() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties().put(
                PREFIX + "ssl.socketFactory",
                mock(SSLSocketFactory.class));

        assertRejected(
                sender,
                PREFIX + "ssl.socketFactory");
    }

    @Test
    void shouldRejectEmptyTrustOverride() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.trust", "");

        assertRejected(sender, PREFIX + "ssl.trust");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "TLSv1.2",
            "TLSv1.3",
            "TLSv1.2 TLSv1.3"
    })
    void shouldAcceptModernTlsProtocols(
            String protocols) {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.protocols", protocols);

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SSLv3",
            "TLSv1",
            "TLSv1.1",
            "TLSv1.2 TLSv1.1",
            "TLSv1.4"
    })
    void shouldRejectUnsupportedTlsProtocols(
            String protocols) {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.protocols", protocols);

        assertRejected(sender, "only TLSv1.2 and TLSv1.3");
    }

    @Test
    void shouldRejectMissingTlsProtocols() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties().remove(
                PREFIX + "ssl.protocols");

        assertRejected(
                sender,
                "explicit TLS protocol configuration");
    }

    @Test
    void shouldRejectBlankTlsProtocols() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.protocols", " ");

        assertRejected(
                sender,
                "explicit TLS protocol configuration");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "connectiontimeout",
            "timeout",
            "writetimeout"
    })
    void shouldRejectUnlimitedTimeout(
            String property) {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + property, "0");

        assertRejected(sender, PREFIX + property);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "-1",
            "30001",
            "invalid",
            "2147483648"
    })
    void shouldRejectInvalidTimeout(
            String value) {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "timeout", value);

        assertRejected(sender, PREFIX + "timeout");
    }

    @Test
    void shouldRejectMissingTimeout() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties().remove(
                PREFIX + "connectiontimeout");

        assertRejected(
                sender,
                PREFIX + "connectiontimeout");
    }

    @Test
    void shouldAcceptMaximumTimeout() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "connectiontimeout", "30000");
        set(sender, PREFIX + "timeout", "30000");
        set(sender, PREFIX + "writetimeout", "30000");

        assertDoesNotThrow(() ->
                ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));
    }

    @Test
    void shouldRejectInvalidBoolean() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.enable", "invalid");

        assertRejected(sender, PREFIX + "ssl.enable");
    }

    @Test
    void shouldRejectNonStringBoolean() {

        JavaMailSenderImpl sender = secureSender();

        sender.getJavaMailProperties().put(
                PREFIX + "ssl.enable",
                Boolean.TRUE);

        assertRejected(sender, PREFIX + "ssl.enable");
    }

    @Test
    void shouldRejectUnsupportedMailProtocol() {

        JavaMailSenderImpl sender = secureSender();

        sender.setProtocol("smtps");

        assertRejected(sender, "smtp protocol");
    }

    @Test
    void shouldRejectMailDebugProperty() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, "mail.debug", "true");

        assertRejected(sender, "debug logging");
    }

    @Test
    void shouldRejectSessionDebugLogging() {

        JavaMailSenderImpl sender = secureSender();

        sender.getSession().setDebug(true);

        assertRejected(sender, "debug logging");
    }

    @Test
    void shouldNotExposeUnsafePropertyValue() {

        JavaMailSenderImpl sender = secureSender();

        String sensitiveValue = "synthetic-sensitive-value";

        set(sender, PREFIX + "ssl.trust", sensitiveValue);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));

        assertFalse(
                exception.getMessage().contains(sensitiveValue));
    }

    @Test
    void shouldStartProductionWithSecureMailSender() {

        try (var context = createContext(
                "prod", true, secureSender())) {

            assertDoesNotThrow(context::refresh);

            assertTrue(context.isActive());

            assertNotNull(
                    context.getBean(JavaMailSender.class));
        }
    }

    @Test
    void shouldRejectInsecureProductionMailSender() {

        JavaMailSenderImpl sender = secureSender();

        set(sender, PREFIX + "ssl.trust", "*");

        try (var context = createContext(
                "prod", true, sender)) {

            assertStartupRejected(
                    context,
                    PREFIX + "ssl.trust");
        }
    }

    @Test
    void shouldRejectCustomProductionMailSender() {

        JavaMailSender sender = mock(JavaMailSender.class);

        try (var context = createContext(
                "prod", true, sender)) {

            assertStartupRejected(
                    context,
                    "validated JavaMailSenderImpl");
        }
    }

    @Test
    void shouldPreserveLocalDevelopmentMailConfiguration() {

        JavaMailSenderImpl sender =
                new JavaMailSenderImpl();

        try (var context = createContext(
                "local", true, sender)) {

            assertDoesNotThrow(context::refresh);

            assertTrue(context.isActive());
        }
    }

    @Test
    void shouldPreserveDisabledProductionEmail() {

        JavaMailSenderImpl sender =
                new JavaMailSenderImpl();

        try (var context = createContext(
                "prod", false, sender)) {

            assertDoesNotThrow(context::refresh);

            assertTrue(context.isActive());
        }
    }

    @Test
    void shouldValidateActualAutoConfiguredMailSender() {

        try (var context = createAutoConfiguredContext(
                false)) {

            assertDoesNotThrow(context::refresh);

            JavaMailSenderImpl sender = assertInstanceOf(
                    JavaMailSenderImpl.class,
                    context.getBean(JavaMailSender.class));

            assertEquals(
                    "TLSv1.2 TLSv1.3",
                    sender.getSession()
                            .getProperties()
                            .getProperty(
                                    PREFIX + "ssl.protocols"));
        }
    }

    @Test
    void shouldRejectUnsafeAutoConfiguredMailSender() {

        try (var context = createAutoConfiguredContext(
                true)) {

            assertStartupRejected(
                    context,
                    PREFIX + "ssl.trust");
        }
    }

    @Test
    void shouldRejectAutoConfiguredSmtpSslBundle() {

        try (var context = createAutoConfiguredContext(false)) {

            MockEnvironment environment =
                    (MockEnvironment) context.getEnvironment();

            environment.setProperty(
                    "spring.mail.ssl.bundle",
                    "test-smtp-bundle");

            org.springframework.boot.ssl.SslBundles bundles =
                    mock(org.springframework.boot.ssl.SslBundles.class);

            org.mockito.Mockito.when(
                    bundles.getBundle("test-smtp-bundle"))
                    .thenReturn(
                            org.springframework.boot.ssl.SslBundle.of(org.springframework.boot.ssl.SslStoreBundle.NONE));

            context.registerBean(
                    org.springframework.boot.ssl.SslBundles.class,
                    () -> bundles);

            assertStartupRejected(
                    context,
                    PREFIX + "ssl.socketFactory");
        }
    }

    private JavaMailSenderImpl secureSender() {

        JavaMailSenderImpl sender =
                new JavaMailSenderImpl();

        sender.setProtocol("smtp");
        sender.setHost("smtp.example.invalid");
        sender.setPort(587);
        sender.setUsername("smtp-test-user");
        sender.setPassword("smtp-test-password");

        Properties properties = new Properties();

        properties.setProperty(
                PREFIX + "ssl.enable", "false");

        properties.setProperty(
                PREFIX + "starttls.enable", "true");

        properties.setProperty(
                PREFIX + "starttls.required", "true");

        properties.setProperty(
                PREFIX + "ssl.checkserveridentity", "true");

        properties.setProperty(
                PREFIX + "ssl.protocols",
                "TLSv1.2 TLSv1.3");

        properties.setProperty(
                PREFIX + "connectiontimeout", "5000");

        properties.setProperty(
                PREFIX + "timeout", "5000");

        properties.setProperty(
                PREFIX + "writetimeout", "5000");

        properties.setProperty("mail.debug", "false");

        properties.setProperty("mail.smtp.auth", "true");

        sender.setJavaMailProperties(properties);

        return sender;
    }

    private void set(
            JavaMailSenderImpl sender,
            String property,
            String value) {

        sender.getJavaMailProperties()
                .setProperty(property, value);
    }

    private void assertRejected(
            JavaMailSenderImpl sender,
            String expectedMessage) {

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionMailSenderSecurityConfig
                        .validateEffectiveConfiguration(sender));

        assertTrue(
                exception.getMessage()
                        .contains(expectedMessage),
                exception.getMessage());
    }

    private AnnotationConfigApplicationContext createContext(
            String profile,
            boolean enabled,
            JavaMailSender sender) {

        MockEnvironment environment =
                new MockEnvironment();

        environment.setActiveProfiles(profile);

        environment.setProperty(
                "app.mail.enabled",
                Boolean.toString(enabled));

        AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext();

        context.setEnvironment(environment);

        context.register(
                ProductionMailSenderSecurityConfig.class);

        context.registerBean(
                "testMailSender",
                JavaMailSender.class,
                () -> sender);

        return context;
    }

    private AnnotationConfigApplicationContext
            createAutoConfiguredContext(
                    boolean unsafeTrust) {

        MockEnvironment environment =
                new MockEnvironment();

        environment.setActiveProfiles("prod");

        environment.setProperty(
                "app.mail.enabled", "true");

        environment.setProperty(
                "spring.mail.host",
                "smtp.example.invalid");

        environment.setProperty(
                "spring.mail.port", "587");

        environment.setProperty(
                "spring.mail.protocol", "smtp");

        environment.setProperty("spring.mail.username", "smtp-test-user");
        environment.setProperty("spring.mail.password", "smtp-test-password");

        secureSender().getJavaMailProperties()
                .forEach((key, value) ->
                        environment.setProperty(
                                "spring.mail.properties." + key,
                                value.toString()));

        if (unsafeTrust) {

            environment.setProperty(
                    "spring.mail.properties."
                            + PREFIX + "ssl.trust",
                    "*");
        }

        AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext();

        context.setEnvironment(environment);

        context.register(
                ProductionMailSenderSecurityConfig.class,
                MailSenderAutoConfiguration.class);

        return context;
    }

    private void assertStartupRejected(
            AnnotationConfigApplicationContext context,
            String expectedMessage) {

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                context::refresh);

        Throwable cause = exception;

        boolean expectedFailure = false;

        while (cause != null) {

            if (cause instanceof IllegalStateException
                    && cause.getMessage() != null
                    && cause.getMessage()
                            .contains(expectedMessage)) {

                expectedFailure = true;
                break;
            }

            cause = cause.getCause();
        }

        assertTrue(
                expectedFailure,
                "Expected production mail sender "
                        + "security validation failure");

        assertFalse(context.isActive());
    }
}