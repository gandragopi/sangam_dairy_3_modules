package com.sangam.sangamdairybackend.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

public class TestDatabaseSafetyInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String EXPECTED_URL =
            "jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test";

    private static final String EXPECTED_DATABASE =
            "sangam_dairy_customer_security_test";

    private static final String EXPECTED_USERNAME =
            "sangam_dairy_customer_security_test_user";

    @Override
    public void initialize(ConfigurableApplicationContext context) {

        Environment environment = context.getEnvironment();

        String url = environment.getProperty("spring.datasource.url");
        String username = environment.getProperty("spring.datasource.username");
        String password = environment.getProperty("spring.datasource.password");

        if (!EXPECTED_URL.equals(url)) {
            throw new IllegalStateException(
                    "Unsafe test datasource URL. Test execution blocked.");
        }

        if (!EXPECTED_USERNAME.equals(username)) {
            throw new IllegalStateException(
                    "Unsafe test datasource username. Test execution blocked.");
        }

        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Dedicated test database password is required.");
        }

        if (environment.matchesProfiles("prod")) {
            throw new IllegalStateException(
                    "Production profile is prohibited during integration tests.");
        }

        if (!"true".equalsIgnoreCase(
                environment.getProperty("spring.flyway.enabled"))) {
            throw new IllegalStateException(
                    "Flyway must be enabled during integration tests.");
        }

        if (!"validate".equals(
                environment.getProperty("spring.jpa.hibernate.ddl-auto"))) {
            throw new IllegalStateException(
                    "Hibernate schema validation is required.");
        }

        rejectOverride(environment, "spring.flyway.url");
        rejectOverride(environment, "spring.flyway.user");
        rejectOverride(environment, "spring.flyway.password");
        rejectOverride(environment, "spring.datasource.hikari.jdbc-url");
        rejectOverride(environment, "spring.datasource.hikari.username");
        rejectOverride(environment, "spring.datasource.hikari.password");
        rejectOverride(environment, "spring.datasource.jndi-name");

        if (!environment.getProperty(
                "spring.flyway.clean-disabled", Boolean.class, true)) {
            throw new IllegalStateException(
                    "Flyway clean must remain disabled.");
        }

        verifyDatabaseIdentity(url, username, password);
    }

    private void rejectOverride(
            Environment environment, String property) {

        String value = environment.getProperty(property);

        if (value != null && !value.isBlank()) {
            throw new IllegalStateException(
                    "Unsafe test configuration override: " + property);
        }
    }

    private void verifyDatabaseIdentity(
            String url, String username, String password) {

        String sql = """
                SELECT current_database(),
                       current_user,
                       session_user,
                       rolsuper,
                       rolcreatedb,
                       rolcreaterole,
                       rolreplication,
                       rolbypassrls
                FROM pg_roles
                WHERE rolname = current_user
                """;

        try (Connection connection =
                     DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            if (!result.next()
                    || !EXPECTED_DATABASE.equals(result.getString(1))
                    || !EXPECTED_USERNAME.equals(result.getString(2))
                    || !EXPECTED_USERNAME.equals(result.getString(3))
                    || result.getBoolean(4)
                    || result.getBoolean(5)
                    || result.getBoolean(6)
                    || result.getBoolean(7)
                    || result.getBoolean(8)) {

                throw new IllegalStateException(
                        "Unsafe PostgreSQL test database identity or privileges.");
            }

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Dedicated test database safety verification failed. "
                            + "Test execution blocked.");
        }
    }
}