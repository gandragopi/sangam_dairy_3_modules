package com.sangam.sangamdairybackend.config;

import org.springframework.core.env.Environment;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

public final class ProductionSmtpSecurityValidator {

        private static final String SMTP_PREFIX = "spring.mail.properties.mail.smtp.";

        private static final int MAX_TIMEOUT_MILLIS = 30_000;

        private ProductionSmtpSecurityValidator() {
        }

        public static void validate(Environment environment) {

                boolean mailEnabled = readBoolean(
                                environment,
                                "app.mail.enabled",
                                false);

                // Preserve optional email functionality.

                if (!mailEnabled) {
                        return;
                }

                // Require the standard SMTP transport.

                String protocol = environment.getProperty(
                                "spring.mail.protocol",
                                "smtp");

                if (!"smtp".equalsIgnoreCase(protocol)) {

                        throw new IllegalStateException(
                                        "Production email requires the smtp protocol");
                }

                // Prevent external mail sessions from bypassing
                // the validated SMTP configuration.

                rejectConfigured(
                                environment,
                                "spring.mail.jndi-name");

                boolean sslEnabled = readBoolean(
                                environment,
                                SMTP_PREFIX + "ssl.enable",
                                false);

                boolean startTlsEnabled = readBoolean(
                                environment,
                                SMTP_PREFIX + "starttls.enable",
                                false);

                boolean startTlsRequired = readBoolean(
                                environment,
                                SMTP_PREFIX + "starttls.required",
                                false);

                // Require implicit TLS or mandatory STARTTLS.

                if (!sslEnabled
                                && !(startTlsEnabled && startTlsRequired)) {

                        throw new IllegalStateException(
                                        "Production SMTP requires implicit TLS "
                                                        + "or mandatory STARTTLS");
                }

                // Require certificate hostname verification.

                if (!readBoolean(
                                environment,
                                SMTP_PREFIX + "ssl.checkserveridentity",
                                false)) {

                        throw new IllegalStateException(
                                        "Production SMTP requires certificate "
                                                        + "hostname verification");
                }

                // Reject certificate trust bypasses and custom
                // socket factories that could bypass standard TLS.

                rejectConfigured(
                                environment,
                                SMTP_PREFIX + "ssl.trust");

                rejectConfigured(
                                environment,
                                SMTP_PREFIX + "ssl.socketFactory");

                rejectConfigured(
                                environment,
                                SMTP_PREFIX + "ssl.socketFactory.class");

                rejectConfigured(
                                environment,
                                SMTP_PREFIX + "socketFactory");

                rejectConfigured(
                                environment,
                                SMTP_PREFIX + "socketFactory.class");

                // Reject explicit legacy TLS protocol settings.

                String protocols = environment.getProperty(
                                SMTP_PREFIX + "ssl.protocols");

                if (protocols != null && !protocols.isBlank()) {

                        for (String configuredProtocol : protocols.trim().split("\\s+")) {

                                if (!"TLSv1.2".equals(configuredProtocol)
                                                && !"TLSv1.3".equals(configuredProtocol)) {

                                        throw new IllegalStateException(
                                                        "Production SMTP permits only "
                                                                        + "TLSv1.2 and TLSv1.3");
                                }
                        }
                }
                // Prevent indefinitely blocked SMTP workers.

        validateTimeout(
                environment,
                SMTP_PREFIX + "connectiontimeout");

        validateTimeout(
                environment,
                SMTP_PREFIX + "timeout");

        validateTimeout(
                environment,
                SMTP_PREFIX + "writetimeout");

        // Require authenticated SMTP when production email is enabled.

        if (!readBoolean(
                environment,
                SMTP_PREFIX + "auth",
                false)) {

            throw new IllegalStateException(
                    "Production SMTP requires authentication");
        }

        requireNonBlank(environment, "spring.mail.host");
        requireNonBlank(environment, "spring.mail.username");
        requireNonBlank(environment, "spring.mail.password");

        validatePort(environment);
        validateSenderAddress(environment);
    }

private static void validateSenderAddress(
                        Environment environment) {

                requireNonBlank(environment, "app.mail.from");

                String value = environment.getProperty(
                                "app.mail.from");

                if (value == null
                                || value.length() > 254
                                || !value.equals(value.strip())
                                || value.chars().anyMatch(
                                                Character::isISOControl)) {

                        throw new IllegalStateException(
                                        "Invalid production SMTP sender address");
                }

                try {

                        InternetAddress[] addresses = InternetAddress.parse(value, true);

                        if (addresses.length != 1
                                        || addresses[0].isGroup()
                                        || addresses[0].getPersonal() != null
                                        || !value.equals(
                                                        addresses[0].getAddress())) {

                                throw new AddressException(
                                                "Invalid sender address");
                        }

                        addresses[0].validate();

                } catch (AddressException exception) {

                        throw new IllegalStateException(
                                        "Invalid production SMTP sender address");
                }
        }

        private static void requireNonBlank(
                        Environment environment,
                        String property) {

                String value;

                try {

                        value = environment.getProperty(property);

                } catch (IllegalArgumentException exception) {

                        throw new IllegalStateException(
                                        "Missing production SMTP configuration: "
                                                        + property);
                }

                if (value == null
                                || value.isBlank()
                                || value.contains("${")) {

                        throw new IllegalStateException(
                                        "Missing production SMTP configuration: "
                                                        + property);
                }
        }

        private static void validatePort(
                        Environment environment) {

                String value = environment.getProperty(
                                "spring.mail.port");

                int port;

                try {

                        port = Integer.parseInt(value);

                } catch (NumberFormatException exception) {

                        throw new IllegalStateException(
                                        "Invalid production SMTP port");
                }

                if (port < 1 || port > 65535) {

                        throw new IllegalStateException(
                                        "Production SMTP port must be between "
                                                        + "1 and 65535");
                }
        }

        private static boolean readBoolean(
                        Environment environment,
                        String property,
                        boolean defaultValue) {

                String value = environment.getProperty(property);

                if (value == null) {
                        return defaultValue;
                }

                if ("true".equalsIgnoreCase(value)) {
                        return true;
                }

                if ("false".equalsIgnoreCase(value)) {
                        return false;
                }

                throw new IllegalStateException(
                                "Invalid production boolean configuration: "
                                                + property);
        }

        private static void rejectConfigured(
                        Environment environment,
                        String property) {

                String value = environment.getProperty(property);

                if (value != null && !value.isBlank()) {

                        throw new IllegalStateException(
                                        "Production SMTP prohibits configuration: "
                                                        + property);
                }
        }

        private static void validateTimeout(
                        Environment environment,
                        String property) {

                String value = environment.getProperty(property);

                int timeout;

                try {

                        timeout = Integer.parseInt(value);

                } catch (NumberFormatException exception) {

                        throw new IllegalStateException(
                                        "Invalid production SMTP timeout: "
                                                        + property);
                }

                if (timeout <= 0
                                || timeout > MAX_TIMEOUT_MILLIS) {

                        throw new IllegalStateException(
                                        "Production SMTP timeout must be between "
                                                        + "1 and 30000 milliseconds: "
                                                        + property);
                }
        }
}