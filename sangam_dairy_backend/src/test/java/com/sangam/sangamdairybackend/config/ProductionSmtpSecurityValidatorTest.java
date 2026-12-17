package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class ProductionSmtpSecurityValidatorTest {

    private static final String SMTP =
            "spring.mail.properties.mail.smtp.";

    private MockEnvironment environment;

    @BeforeEach
    void setUp() {

        environment = new MockEnvironment();

        environment.setActiveProfiles("prod");

        environment.setProperty(
                "app.mail.enabled", "true");

        environment.setProperty(
                "spring.mail.protocol", "smtp");

        environment.setProperty(
                SMTP + "ssl.enable", "false");

        environment.setProperty(
                SMTP + "starttls.enable", "true");

        environment.setProperty(
                SMTP + "starttls.required", "true");

        environment.setProperty(
                SMTP + "ssl.checkserveridentity", "true");

        environment.setProperty(
                SMTP + "connectiontimeout", "5000");

        environment.setProperty(
                SMTP + "timeout", "5000");

        environment.setProperty(
                SMTP + "writetimeout", "5000");

        environment.setProperty("spring.mail.host", "smtp.example.invalid");
        environment.setProperty("spring.mail.port", "587");
        environment.setProperty("spring.mail.username", "smtp-test-user");
        environment.setProperty("spring.mail.password", "smtp-test-password");
        environment.setProperty("app.mail.from", "admin@example.invalid");
        environment.setProperty("spring.mail.properties.mail.smtp.auth", "true");
    }

    // =====================================================
    // VALID SMTP CONFIGURATIONS
    // =====================================================

    @Test
    void shouldAcceptMandatoryStartTls() {

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldAcceptImplicitTls() {

        environment.setProperty(
                SMTP + "ssl.enable", "true");

        environment.setProperty(
                SMTP + "starttls.enable", "false");

        environment.setProperty(
                SMTP + "starttls.required", "false");

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldAcceptTls12() {

        environment.setProperty(
                SMTP + "ssl.protocols", "TLSv1.2");

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldAcceptTls13() {

        environment.setProperty(
                SMTP + "ssl.protocols", "TLSv1.3");

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldAcceptTls12AndTls13() {

        environment.setProperty(
                SMTP + "ssl.protocols",
                "TLSv1.2 TLSv1.3");

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldAcceptMaximumTimeouts() {

        environment.setProperty(
                SMTP + "connectiontimeout", "30000");

        environment.setProperty(
                SMTP + "timeout", "30000");

        environment.setProperty(
                SMTP + "writetimeout", "30000");

        assertDoesNotThrow(this::validate);
    }

    // =====================================================
    // OPTIONAL EMAIL FUNCTIONALITY
    // =====================================================

    @Test
    void shouldAllowDisabledEmailWithoutSmtpConfiguration() {

        environment = new MockEnvironment();

        environment.setProperty(
                "app.mail.enabled", "false");

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldDefaultToDisabledEmail() {

        environment = new MockEnvironment();

        assertDoesNotThrow(this::validate);
    }

    @Test
    void shouldRejectInvalidEmailEnabledValue() {

        assertRejectedSetting(
                "app.mail.enabled",
                "invalid",
                "Invalid production boolean configuration");
    }

    // =====================================================
    // SMTP ENCRYPTION
    // =====================================================

    @Test
    void shouldRejectUnencryptedSmtp() {

        environment.setProperty(
                SMTP + "starttls.enable", "false");

        environment.setProperty(
                SMTP + "starttls.required", "false");

        assertRejected(
                "Production SMTP requires implicit TLS");
    }

    @Test
    void shouldRejectOptionalStartTls() {

        assertRejectedSetting(
                SMTP + "starttls.required",
                "false",
                "Production SMTP requires implicit TLS");
    }

    @Test
    void shouldRejectDisabledStartTlsWithRequiredFlag() {

        assertRejectedSetting(
                SMTP + "starttls.enable",
                "false",
                "Production SMTP requires implicit TLS");
    }

    @Test
    void shouldRejectInvalidSslEnabledValue() {

        assertRejectedSetting(
                SMTP + "ssl.enable",
                "invalid",
                "Invalid production boolean configuration");
    }

    @Test
    void shouldRejectInvalidStartTlsEnabledValue() {

        assertRejectedSetting(
                SMTP + "starttls.enable",
                "invalid",
                "Invalid production boolean configuration");
    }

    @Test
    void shouldRejectInvalidStartTlsRequiredValue() {

        assertRejectedSetting(
                SMTP + "starttls.required",
                "invalid",
                "Invalid production boolean configuration");
    }

    // =====================================================
    // CERTIFICATE AND HOSTNAME VALIDATION
    // =====================================================

    @Test
    void shouldRejectDisabledHostnameVerification() {

        assertRejectedSetting(
                SMTP + "ssl.checkserveridentity",
                "false",
                "Production SMTP requires certificate");
    }

    @Test
    void shouldRejectInvalidHostnameVerificationValue() {

        assertRejectedSetting(
                SMTP + "ssl.checkserveridentity",
                "invalid",
                "Invalid production boolean configuration");
    }

    @Test
    void shouldRejectWildcardCertificateTrust() {

        assertRejectedSetting(
                SMTP + "ssl.trust",
                "*",
                "Production SMTP prohibits configuration");
    }

    @Test
    void shouldRejectExplicitCertificateTrustOverride() {

        assertRejectedSetting(
                SMTP + "ssl.trust",
                "smtp.example.com",
                "Production SMTP prohibits configuration");
    }

    @Test
    void shouldRejectCustomSslSocketFactory() {

        assertRejectedSetting(
                SMTP + "ssl.socketFactory",
                "customFactory",
                "Production SMTP prohibits configuration");
    }

    @Test
    void shouldRejectCustomSslSocketFactoryClass() {

        assertRejectedSetting(
                SMTP + "ssl.socketFactory.class",
                "example.CustomSslSocketFactory",
                "Production SMTP prohibits configuration");
    }

    @Test
    void shouldRejectCustomSocketFactory() {

        assertRejectedSetting(
                SMTP + "socketFactory",
                "customFactory",
                "Production SMTP prohibits configuration");
    }

    @Test
    void shouldRejectCustomSocketFactoryClass() {

        assertRejectedSetting(
                SMTP + "socketFactory.class",
                "example.CustomSocketFactory",
                "Production SMTP prohibits configuration");
    }

    // =====================================================
    // SMTP TRANSPORT AND TLS PROTOCOLS
    // =====================================================

    @Test
    void shouldRejectUnsupportedMailProtocol() {

        assertRejectedSetting(
                "spring.mail.protocol",
                "smtps",
                "Production email requires the smtp protocol");
    }

    @Test
    void shouldRejectExternalJndiMailSession() {

        assertRejectedSetting(
                "spring.mail.jndi-name",
                "java:comp/env/mail/Session",
                "Production SMTP prohibits configuration");
    }

    @Test
    void shouldRejectTls10() {

        assertRejectedSetting(
                SMTP + "ssl.protocols",
                "TLSv1",
                "Production SMTP permits only");
    }

    @Test
    void shouldRejectTls11() {

        assertRejectedSetting(
                SMTP + "ssl.protocols",
                "TLSv1.1",
                "Production SMTP permits only");
    }

    @Test
    void shouldRejectSsl3() {

        assertRejectedSetting(
                SMTP + "ssl.protocols",
                "SSLv3",
                "Production SMTP permits only");
    }

    @Test
    void shouldRejectMixedModernAndLegacyTlsProtocols() {

        assertRejectedSetting(
                SMTP + "ssl.protocols",
                "TLSv1.2 TLSv1.1",
                "Production SMTP permits only");
    }

    // =====================================================
    // CONNECTION TIMEOUT
    // =====================================================

    @Test
    void shouldRejectZeroConnectionTimeout() {

        assertRejectedSetting(
                SMTP + "connectiontimeout",
                "0",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectNegativeConnectionTimeout() {

        assertRejectedSetting(
                SMTP + "connectiontimeout",
                "-1",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectExcessiveConnectionTimeout() {

        assertRejectedSetting(
                SMTP + "connectiontimeout",
                "30001",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectInvalidConnectionTimeout() {

        assertRejectedSetting(
                SMTP + "connectiontimeout",
                "invalid",
                "Invalid production SMTP timeout");
    }

    // =====================================================
    // READ TIMEOUT
    // =====================================================

    @Test
    void shouldRejectZeroReadTimeout() {

        assertRejectedSetting(
                SMTP + "timeout",
                "0",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectNegativeReadTimeout() {

        assertRejectedSetting(
                SMTP + "timeout",
                "-1",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectExcessiveReadTimeout() {

        assertRejectedSetting(
                SMTP + "timeout",
                "30001",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectInvalidReadTimeout() {

        assertRejectedSetting(
                SMTP + "timeout",
                "invalid",
                "Invalid production SMTP timeout");
    }

    // =====================================================
    // WRITE TIMEOUT
    // =====================================================

    @Test
    void shouldRejectZeroWriteTimeout() {

        assertRejectedSetting(
                SMTP + "writetimeout",
                "0",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectNegativeWriteTimeout() {

        assertRejectedSetting(
                SMTP + "writetimeout",
                "-1",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectExcessiveWriteTimeout() {

        assertRejectedSetting(
                SMTP + "writetimeout",
                "30001",
                "Production SMTP timeout must be between");
    }

    @Test
    void shouldRejectInvalidWriteTimeout() {

        assertRejectedSetting(
                SMTP + "writetimeout",
                "invalid",
                "Invalid production SMTP timeout");
    }

    // =====================================================
    // MISSING CONFIGURATION
    // =====================================================

    @Test
    void shouldRejectMissingTimeoutConfiguration() {

        environment = new MockEnvironment();

        environment.setProperty(
                "app.mail.enabled", "true");

        environment.setProperty(
                SMTP + "starttls.enable", "true");

        environment.setProperty(
                SMTP + "starttls.required", "true");

        environment.setProperty(
                SMTP + "ssl.checkserveridentity", "true");

        assertRejected(
                "Invalid production SMTP timeout");
    }

    @Test
    void shouldRejectMissingHostnameVerification() {

        environment = new MockEnvironment();

        environment.setProperty(
                "app.mail.enabled", "true");

        environment.setProperty(
                SMTP + "starttls.enable", "true");

        environment.setProperty(
                SMTP + "starttls.required", "true");

        assertRejected(
                "Production SMTP requires certificate");
    }

    // =====================================================
    // SENSITIVE CONFIGURATION REDACTION
    // =====================================================

    @Test
    void shouldNotExposeRejectedConfigurationValue() {

        String sensitiveValue =
                "SYNTHETIC-SENSITIVE-TEST-VALUE";

        environment.setProperty(
                SMTP + "ssl.trust",
                sensitiveValue);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                this::validate);

        assertFalse(
                exception.getMessage()
                        .contains(sensitiveValue));

        assertTrue(
                exception.getMessage()
                        .contains(SMTP + "ssl.trust"));
    }

    // =====================================================
    // TEST HELPERS
    // =====================================================

    private void validate() {

        ProductionSmtpSecurityValidator
                .validate(environment);
    }

    private void assertRejected(String expectedMessage) {

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                this::validate);

        assertTrue(
                exception.getMessage()
                        .contains(expectedMessage),
                "Unexpected validation message: "
                        + exception.getMessage());
    }

    private void assertRejectedSetting(
            String property,
            String value,
            String expectedMessage) {

        environment.setProperty(property, value);

        assertRejected(expectedMessage);
    }
}