package com.sangam.sangamdairybackend.config;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

@Configuration(proxyBeanMethods = false)
@Profile("prod")
public class ProductionMailSenderSecurityConfig {

    private static final String SMTP_PREFIX =
            "mail.smtp.";

    private static final int MAX_TIMEOUT_MILLIS =
            30_000;

    @Bean
    public static BeanPostProcessor productionMailSenderValidator(
            Environment environment) {

        boolean mailEnabled = environment.getProperty(
                "app.mail.enabled",
                Boolean.class,
                false
        );

        return new BeanPostProcessor() {

            @Override
            public Object postProcessAfterInitialization(
                    Object bean,
                    String beanName) {

                if (!mailEnabled
                        || !(bean instanceof JavaMailSender)) {

                    return bean;
                }

                if (!(bean instanceof JavaMailSenderImpl sender)) {

                    throw new IllegalStateException(
                            "Production email requires a "
                                    + "validated JavaMailSenderImpl"
                    );
                }

                validateEffectiveConfiguration(sender);

                return bean;
            }
        };
    }

    static void validateEffectiveConfiguration(
            JavaMailSenderImpl sender) {

        if (!"smtp".equals(sender.getProtocol())) {

            throw new IllegalStateException(
                    "Production mail sender requires "
                            + "the smtp protocol"
            );
        }

        Properties properties =
                sender.getSession().getProperties();

        boolean sslEnabled = readBoolean(
                properties,
                SMTP_PREFIX + "ssl.enable",
                false
        );

        boolean startTlsEnabled = readBoolean(
                properties,
                SMTP_PREFIX + "starttls.enable",
                false
        );

        boolean startTlsRequired = readBoolean(
                properties,
                SMTP_PREFIX + "starttls.required",
                false
        );

        if (!sslEnabled
                && !(startTlsEnabled && startTlsRequired)) {

            throw new IllegalStateException(
                    "Production mail sender requires "
                            + "implicit TLS or mandatory STARTTLS"
            );
        }

        if (!readBoolean(
                properties,
                SMTP_PREFIX + "ssl.checkserveridentity",
                false)) {

            throw new IllegalStateException(
                    "Production mail sender requires "
                            + "certificate hostname verification"
            );
        }

        rejectConfigured(
                properties,
                SMTP_PREFIX + "ssl.trust"
        );

        rejectConfigured(
                properties,
                SMTP_PREFIX + "ssl.socketFactory"
        );

        rejectConfigured(
                properties,
                SMTP_PREFIX + "ssl.socketFactory.class"
        );

        rejectConfigured(
                properties,
                SMTP_PREFIX + "socketFactory"
        );

        rejectConfigured(
                properties,
                SMTP_PREFIX + "socketFactory.class"
        );

        validateTlsProtocols(properties);

        validateTimeout(
                properties,
                SMTP_PREFIX + "connectiontimeout"
        );

        validateTimeout(
                properties,
                SMTP_PREFIX + "timeout"
        );

        validateTimeout(
                properties,
                SMTP_PREFIX + "writetimeout"
        );

        if (sender.getSession().getDebug()
                || readBoolean(
                        properties,
                        "mail.debug",
                        false)) {

            throw new IllegalStateException(
                    "Production mail sender requires "
                            + "mail debug logging to be disabled"
            );
        }

        // Require authentication on the effective SMTP sender.

        if (!readBoolean(
                properties,
                SMTP_PREFIX + "auth",
                false)) {

            throw new IllegalStateException(
                    "Production mail sender requires authentication"
            );
        }

        requireNonBlank(sender.getHost(), "host");
        requireNonBlank(sender.getUsername(), "username");
        requireNonBlank(sender.getPassword(), "password");

        int port = sender.getPort();

        if (port < 1 || port > 65535) {

            throw new IllegalStateException(
                    "Production mail sender port must "
                            + "be between 1 and 65535"
            );
        }
    }

    private static void requireNonBlank(
            String value,
            String property) {

        if (value == null
                || value.isBlank()
                || value.contains("${")) {

            throw new IllegalStateException(
                    "Missing production mail sender configuration: "
                            + property
            );
        }
    }

    private static void validateTlsProtocols(
            Properties properties) {

        String protocols = properties.getProperty(
                SMTP_PREFIX + "ssl.protocols"
        );

        if (protocols == null || protocols.isBlank()) {

            throw new IllegalStateException(
                    "Production mail sender requires "
                            + "explicit TLS protocol configuration"
            );
        }

        for (String protocol :
                protocols.trim().split("\\s+")) {

            if (!"TLSv1.2".equals(protocol)
                    && !"TLSv1.3".equals(protocol)) {

                throw new IllegalStateException(
                        "Production mail sender permits "
                                + "only TLSv1.2 and TLSv1.3"
                );
            }
        }
    }

    private static boolean readBoolean(
            Properties properties,
            String property,
            boolean defaultValue) {

        String value = properties.getProperty(property);

        if (value == null) {

            if (properties.containsKey(property)) {

                throw new IllegalStateException(
                        "Invalid production mail sender "
                                + "boolean configuration: "
                                + property
                );
            }

            return defaultValue;
        }

        if ("true".equalsIgnoreCase(value)) {
            return true;
        }

        if ("false".equalsIgnoreCase(value)) {
            return false;
        }

        throw new IllegalStateException(
                "Invalid production mail sender "
                        + "boolean configuration: "
                        + property
        );
    }

    private static void rejectConfigured(
            Properties properties,
            String property) {

        if (properties.containsKey(property)
                || properties.getProperty(property) != null) {

            throw new IllegalStateException(
                    "Production mail sender prohibits "
                            + "configuration: "
                            + property
            );
        }
    }

    private static void validateTimeout(
            Properties properties,
            String property) {

        String value = properties.getProperty(property);

        int timeout;

        try {

            timeout = Integer.parseInt(value);

        } catch (NumberFormatException exception) {

            throw new IllegalStateException(
                    "Invalid production mail sender timeout: "
                            + property
            );
        }

        if (timeout <= 0
                || timeout > MAX_TIMEOUT_MILLIS) {

            throw new IllegalStateException(
                    "Production mail sender timeout must "
                            + "be between 1 and 30000 milliseconds: "
                            + property
            );
        }
    }
}