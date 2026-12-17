package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ProductionDataSourceSecurityValidatorTest {

    private MockEnvironment validEnvironment() {

        return new MockEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://database.example.com:5432/admin?sslmode=verify-full&gssencmode=disable"
                )
                .withProperty(
                        "spring.datasource.username",
                        "test_user"
                )
                .withProperty(
                        "spring.datasource.password",
                        "test-password"
                )
                .withProperty(
                        "spring.datasource.driver-class-name",
                        "org.postgresql.Driver"
                );
    }

    @Test
    void acceptsStandardPostgresqlConfiguration() {

        assertDoesNotThrow(() ->
                ProductionDataSourceSecurityValidator.validate(
                        validEnvironment()
                )
        );
    }

    @Test
    void acceptsSafeConnectionPoolSettings() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.maximum-pool-size",
                        "10"
                )
                .withProperty(
                        "spring.datasource.hikari.minimum-idle",
                        "2"
                )
                .withProperty(
                        "spring.datasource.hikari.connection-timeout",
                        "30000"
                );

        assertDoesNotThrow(() ->
                ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @Test
    void acceptsStandardJpaSettings() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.jpa.properties.hibernate.format_sql",
                        "false"
                )
                .withProperty(
                        "spring.jpa.properties.hibernate.jdbc.time_zone",
                        "UTC"
                );

        assertDoesNotThrow(() ->
                ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @Test
    void rejectsAlternativeDatabaseDriver() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.driver-class-name",
                        "com.mysql.cj.jdbc.Driver"
                );

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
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
    })
    void rejectsDatasourceAndFlywayOverrides(String property) {

        MockEnvironment environment = validEnvironment()
                .withProperty(property, "unsafe-test-value");

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "spring.datasource.hikari.data-source-properties.sslmode",
            "spring.datasource.hikari.data-source-properties.sslfactory",
            "spring.datasource.hikari.data-source-properties.sslhostnameverifier",
            "spring.datasource.hikari.data-source-properties.user",
            "spring.datasource.hikari.data-source-properties.password",
            "spring.datasource.hikari.health-check-properties.test",
            "spring.datasource.tomcat.url",
            "spring.datasource.dbcp2.url",
            "spring.datasource.oracleucp.url"
    })
    void rejectsUnsafeDatasourcePropertyMaps(String property) {

        MockEnvironment environment = validEnvironment()
                .withProperty(property, "unsafe-test-value");

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "hibernate.connection.url",
            "hibernate.connection.username",
            "hibernate.connection.password",
            "hibernate.connection.datasource",
            "hibernate.connection.driver_class",
            "hibernate.connection_provider_class",
            "hibernate.hikari.jdbcUrl",
            "hibernate.default_schema",
            "hibernate.default_catalog",
            "hibernate.multi_tenant_connection_provider",
            "jakarta.persistence.jdbc.url",
            "jakarta.persistence.jdbc.user",
            "jakarta.persistence.jdbc.password",
            "jakarta.persistence.jdbc.driver",
            "javax.persistence.jdbc.url",
            "jakarta.persistence.jtaDataSource",
            "jakarta.persistence.nonJtaDataSource"
    })
    void rejectsJpaConnectionOverrides(String property) {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.jpa.properties." + property,
                        "unsafe-test-value"
                );

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SPRING_DATASOURCE_HIKARI_JDBCURL",
            "SPRING_DATASOURCE_HIKARI_USERNAME",
            "SPRING_DATASOURCE_HIKARI_PASSWORD",
            "SPRING_DATASOURCE_HIKARI_DATASOURCECLASSNAME",
            "SPRING_DATASOURCE_HIKARI_DATASOURCEPROPERTIES_SSLMODE",
            "SPRING_DATASOURCE_JNDINAME",
            "SPRING_DATASOURCE_TYPE",
            "SPRING_FLYWAY_URL",
            "SPRING_FLYWAY_USER",
            "SPRING_FLYWAY_PASSWORD"
    })
    void rejectsEnvironmentVariableOverrides(String variable) {

        MockEnvironment environment = validEnvironment();

        environment.getPropertySources().addFirst(
                new SystemEnvironmentPropertySource(
                        "systemEnvironment",
                        Map.of(variable, "unsafe-test-value")
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @Test
    void rejectsRelaxedCamelCaseJdbcUrlOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.jdbcUrl",
                        "jdbc:postgresql://localhost:5432/unsafe"
                );

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @Test
    void rejectsBlankDatasourceOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.jdbc-url",
                        ""
                );

        assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );
    }

    @Test
    void validationErrorsDoNotExposeCredentials() {

        String sensitiveValue = "sensitive-test-password";

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.password",
                        sensitiveValue
                );

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> ProductionDataSourceSecurityValidator.validate(
                        environment
                )
        );

        assertFalse(
                exception.getMessage().contains(sensitiveValue)
        );
    }
}