package com.sangam.sangamdairybackend.config;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

import java.util.Map;
import java.util.Set;

public final class ProductionDataSourceSecurityValidator {

    private static final Set<String> PROHIBITED_PROPERTIES =
            Set.of(
                    "spring.datasource.jndi-name",
                    "spring.datasource.type",

                    "spring.datasource.hikari.jdbc-url",
                    "spring.datasource.hikari.username",
                    "spring.datasource.hikari.password",
                    "spring.datasource.hikari.driver-class-name",
                    "spring.datasource.hikari.data-source-class-name",
                    "spring.datasource.hikari.data-source-jndi",
                    "spring.datasource.hikari.connection-init-sql",
                    "spring.datasource.hikari.schema",
                    "spring.datasource.hikari.catalog",

                    "spring.flyway.url",
                    "spring.flyway.user",
                    "spring.flyway.password",
                    "spring.flyway.driver-class-name",
                    "spring.flyway.init-sqls"
            );

    private static final Set<String> PROHIBITED_MAP_PREFIXES =
            Set.of(
                    "spring.datasource.hikari.data-source-properties",
                    "spring.datasource.hikari.health-check-properties",
                    "spring.datasource.tomcat",
                    "spring.datasource.dbcp2",
                    "spring.datasource.oracleucp"
            );

    private ProductionDataSourceSecurityValidator() {
    }

    public static void validate(Environment environment) {

        Binder binder = Binder.get(environment);

        String driver = binder.bind(
                "spring.datasource.driver-class-name",
                String.class
        ).orElse("org.postgresql.Driver");

        if (!"org.postgresql.Driver".equals(driver)) {

            throw new IllegalStateException(
                    "Production requires the PostgreSQL JDBC driver"
            );
        }

        for (String property : PROHIBITED_PROPERTIES) {

            if (environment.containsProperty(property)
                    || binder.bind(property, String.class).isBound()) {

                throw new IllegalStateException(
                        "Prohibited production datasource override: "
                                + property
                );
            }
        }

        for (String prefix : PROHIBITED_MAP_PREFIXES) {

            Map<String, Object> properties = binder.bind(
                    prefix,
                    Bindable.mapOf(String.class, Object.class)
            ).orElse(Map.of());

            if (environment.containsProperty(prefix)
                    || !properties.isEmpty()) {

                throw new IllegalStateException(
                        "Prohibited production datasource configuration: "
                                + prefix
                );
            }
        }

        Map<String, String> jpaProperties = binder.bind(
                "spring.jpa.properties",
                Bindable.mapOf(String.class, String.class)
        ).orElse(Map.of());

        for (String property : jpaProperties.keySet()) {

            if (property.startsWith("hibernate.connection.")
                    || property.startsWith("hibernate.hikari.")
                    || property.startsWith("jakarta.persistence.jdbc.")
                    || property.startsWith("javax.persistence.jdbc.")
                    || property.equals("hibernate.connection")
                    || property.equals("hibernate.connection_provider_class")
                    || property.equals("hibernate.default_schema")
                    || property.equals("hibernate.default_catalog")
                    || property.equals("hibernate.multi_tenant_connection_provider")
                    || property.equals("jakarta.persistence.jtaDataSource")
                    || property.equals("jakarta.persistence.nonJtaDataSource")) {

                throw new IllegalStateException(
                        "Prohibited production JPA connection override"
                );
            }
        }
    }
}