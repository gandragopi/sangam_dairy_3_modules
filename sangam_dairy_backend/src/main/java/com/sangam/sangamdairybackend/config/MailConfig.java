package com.sangam.sangamdairybackend.config;

import java.util.Properties;

import jakarta.mail.MessagingException;
import jakarta.mail.Transport;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@Configuration
public class MailConfig {

    @Bean
    public JavaMailSender javaMailSender(
            Environment environment) {

        boolean mailEnabled = environment.getProperty(
                "app.mail.enabled",
                Boolean.class,
                false);

        if (!mailEnabled) {

            return new JavaMailSenderImpl() {

                @Override
                protected Transport connectTransport()
                        throws MessagingException {

                    throw new MessagingException(
                            "Email delivery is disabled");
                }
            };
        }

        ProductionSmtpSecurityValidator.validate(environment);

        JavaMailSenderImpl sender =
                new JavaMailSenderImpl();

        sender.setHost(
                environment.getRequiredProperty(
                        "spring.mail.host"));

        sender.setPort(
                environment.getRequiredProperty(
                        "spring.mail.port",
                        Integer.class));

        sender.setUsername(
                environment.getRequiredProperty(
                        "spring.mail.username"));

        sender.setPassword(
                environment.getRequiredProperty(
                        "spring.mail.password"));

        sender.setProtocol("smtp");
        sender.setDefaultEncoding("UTF-8");

        Properties properties = new Properties();

        properties.setProperty(
                "mail.transport.protocol", "smtp");

        properties.setProperty(
                "mail.debug", "false");

        properties.setProperty(
                "mail.debug.auth", "false");

        String[] smtpSettings = {
                "auth",
                "starttls.enable",
                "starttls.required",
                "ssl.enable",
                "ssl.checkserveridentity",
                "ssl.protocols",
                "connectiontimeout",
                "timeout",
                "writetimeout"
        };

        for (String setting : smtpSettings) {

            String key = "mail.smtp." + setting;

            properties.setProperty(
                    key,
                    environment.getRequiredProperty(
                            "spring.mail.properties." + key));
        }

        sender.setJavaMailProperties(properties);

        ProductionMailSenderSecurityConfig
                .validateEffectiveConfiguration(sender);

        return sender;
    }
}