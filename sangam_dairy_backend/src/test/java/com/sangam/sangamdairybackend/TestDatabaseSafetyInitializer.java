package com.sangam.sangamdairybackend;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class TestDatabaseSafetyInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String EXPECTED_URL =
            "jdbc:postgresql://127.0.0.1:5432/sangam_dairy_support_test";

    private static final String EXPECTED_DATABASE =
            "sangam_dairy_support_test";

    private static final String EXPECTED_USERNAME =
            "sangam_dairy_support_test_user";

    @Override
    public void initialize(ConfigurableApplicationContext context) {

        ConfigurableEnvironment environment = context.getEnvironment();

        String url = environment.getProperty("spring.datasource.url");
        String username = environment.getProperty("spring.datasource.username");
        String password = environment.getProperty("spring.datasource.password");

        require(EXPECTED_URL.equals(url),
                "Only the dedicated Support test database URL is permitted.");

        require(EXPECTED_USERNAME.equals(username),
                "Only the dedicated Support test database user is permitted.");

        require(password != null && !password.isBlank(),
                "Test database password must be configured.");

        require(password.equals(System.getenv("SUPPORT_TEST_DB_PASSWORD")),
                "Test database password must come from SUPPORT_TEST_DB_PASSWORD.");

        require("validate".equalsIgnoreCase(
                        environment.getProperty("spring.jpa.hibernate.ddl-auto")),
                "Hibernate ddl-auto must be validate.");

        require(Boolean.TRUE.equals(environment.getProperty(
                        "spring.flyway.enabled", Boolean.class)),
                "Flyway must be enabled.");

        require(Boolean.TRUE.equals(environment.getProperty(
                        "spring.flyway.clean-disabled", Boolean.class)),
                "Flyway clean must be disabled.");

        require(Boolean.FALSE.equals(environment.getProperty(
                        "spring.flyway.baseline-on-migrate", Boolean.class)),
                "Flyway baseline-on-migrate must be disabled.");

        rejectConfiguredProperty(environment, "spring.flyway.url");
        rejectConfiguredProperty(environment, "spring.flyway.user");
        rejectConfiguredProperty(environment, "spring.flyway.password");

        rejectConfiguredProperty(environment, "spring.datasource.jndi-name");
        rejectConfiguredProperty(environment, "spring.datasource.hikari.jdbc-url");
        rejectConfiguredProperty(environment, "spring.datasource.hikari.username");
        rejectConfiguredProperty(environment, "spring.datasource.hikari.password");
        rejectConfiguredProperty(environment, "spring.datasource.hikari.data-source-class-name");
        rejectConfiguredProperty(environment, "spring.datasource.hikari.data-source-jndi");

        rejectConfiguredProperty(environment, "spring.jpa.properties.hibernate.connection.url");
        rejectConfiguredProperty(environment, "spring.jpa.properties.hibernate.connection.username");
        rejectConfiguredProperty(environment, "spring.jpa.properties.hibernate.connection.password");
        rejectConfiguredProperty(environment, "spring.jpa.properties.hibernate.hbm2ddl.auto");

        verifyDatabaseIdentity(url, username, password);

        System.out.println(
                "TEST DATABASE SAFETY CHECK PASSED: "
                        + EXPECTED_DATABASE
                        + " / "
                        + EXPECTED_USERNAME
        );
    }

    private void verifyDatabaseIdentity(
            String url,
            String username,
            String password) {

        String sql = """
                SELECT current_database() AS database_name,
                       current_user AS username,
                       session_user AS session_username,
                       rolsuper,
                       rolcreatedb,
                       rolcreaterole,
                       rolreplication,
                       rolbypassrls
                FROM pg_catalog.pg_roles
                WHERE rolname = current_user
                """;

        try (
                Connection connection =
                        DriverManager.getConnection(url, username, password);

                PreparedStatement statement =
                        connection.prepareStatement(sql);

                ResultSet result = statement.executeQuery()
        ) {

            require(result.next(),
                    "Unable to verify test database identity.");

            require(EXPECTED_DATABASE.equals(
                            result.getString("database_name")),
                    "Connected database is not the dedicated test database.");

            require(EXPECTED_USERNAME.equals(
                            result.getString("username")),
                    "Connected database user is not the dedicated test user.");

            require(EXPECTED_USERNAME.equals(
                            result.getString("session_username")),
                    "Database session user is not the dedicated test user.");

            require(!result.getBoolean("rolsuper"),
                    "Test database user must not be a superuser.");

            require(!result.getBoolean("rolcreatedb"),
                    "Test database user must not have CREATEDB permission.");

            require(!result.getBoolean("rolcreaterole"),
                    "Test database user must not have CREATEROLE permission.");

            require(!result.getBoolean("rolreplication"),
                    "Test database user must not have REPLICATION permission.");

            require(!result.getBoolean("rolbypassrls"),
                    "Test database user must not have BYPASSRLS permission.");

        } catch (SQLException exception) {

            throw new IllegalStateException(
                    "TEST DATABASE SAFETY CHECK FAILED: "
                            + "Unable to verify the dedicated test database. "
                            + "SQLState: " + exception.getSQLState()
            );
        }
    }

    private void rejectConfiguredProperty(
            ConfigurableEnvironment environment,
            String propertyName) {

        String value = environment.getProperty(propertyName);

        require(value == null || value.isBlank(),
                "Unsafe test configuration property: " + propertyName);
    }

    private void require(boolean condition, String message) {

        if (!condition) {
            throw new IllegalStateException(
                    "TEST DATABASE SAFETY CHECK FAILED: " + message
            );
        }
    }
}