package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestDatabaseSafetyInitializerTest {

    private final TestDatabaseSafetyInitializer initializer =
            new TestDatabaseSafetyInitializer();

    private MockEnvironment validEnvironment() {

        return new MockEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test")
                .withProperty(
                        "spring.datasource.username",
                        "sangam_dairy_customer_security_test_user")
                .withProperty(
                        "spring.datasource.password",
                        "unit-test-placeholder")
                .withProperty(
                        "spring.flyway.enabled", "true")
                .withProperty(
                        "spring.flyway.clean-disabled", "true")
                .withProperty(
                        "spring.jpa.hibernate.ddl-auto", "validate");
    }

    private void assertBlocked(
            MockEnvironment environment,
            String expectedMessage) {

        try (GenericApplicationContext context =
                     new GenericApplicationContext()) {

            context.setEnvironment(environment);

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> initializer.initialize(context));

            assertTrue(
                    exception.getMessage().contains(expectedMessage),
                    exception.getMessage());
        }
    }

    @Test
    void rejectsAdminDatabase() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://localhost:5432/sangam_dairy_admin");

        assertBlocked(environment, "Unsafe test datasource URL");
    }

    @Test
    void rejectsCustomerDevelopmentDatabase() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.url",
                        "jdbc:postgresql://localhost:5432/sangam_dairy_customer_dev");

        assertBlocked(environment, "Unsafe test datasource URL");
    }

    @Test
    void rejectsPostgresSuperuser() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.username", "postgres");

        assertBlocked(environment, "Unsafe test datasource username");
    }

    @Test
    void rejectsBlankPassword() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.password", "");

        assertBlocked(environment, "password is required");
    }

    @Test
    void rejectsProductionProfile() {

        MockEnvironment environment = validEnvironment();

        environment.setActiveProfiles("prod");

        assertBlocked(environment, "Production profile is prohibited");
    }

    @Test
    void rejectsDisabledFlyway() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.flyway.enabled", "false");

        assertBlocked(environment, "Flyway must be enabled");
    }

    @Test
    void rejectsHibernateCreate() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.jpa.hibernate.ddl-auto", "create");

        assertBlocked(environment, "Hibernate schema validation");
    }

    @Test
    void rejectsHibernateUpdate() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.jpa.hibernate.ddl-auto", "update");

        assertBlocked(environment, "Hibernate schema validation");
    }

    @Test
    void rejectsHibernateCreateDrop() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.jpa.hibernate.ddl-auto", "create-drop");

        assertBlocked(environment, "Hibernate schema validation");
    }

    @Test
    void rejectsFlywayCleanEnabled() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.flyway.clean-disabled", "false");

        assertBlocked(environment, "Flyway clean must remain disabled");
    }

    @Test
    void rejectsFlywayUrlOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.flyway.url",
                        "jdbc:postgresql://localhost:5432/postgres");

        assertBlocked(environment, "spring.flyway.url");
    }

    @Test
    void rejectsFlywayUserOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.flyway.user", "postgres");

        assertBlocked(environment, "spring.flyway.user");
    }

    @Test
    void rejectsFlywayPasswordOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.flyway.password", "placeholder");

        assertBlocked(environment, "spring.flyway.password");
    }

    @Test
    void rejectsHikariUrlOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.jdbc-url",
                        "jdbc:postgresql://localhost:5432/postgres");

        assertBlocked(environment, "spring.datasource.hikari.jdbc-url");
    }

    @Test
    void rejectsHikariUsernameOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.username", "postgres");

        assertBlocked(environment, "spring.datasource.hikari.username");
    }

    @Test
    void rejectsHikariPasswordOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.hikari.password", "placeholder");

        assertBlocked(environment, "spring.datasource.hikari.password");
    }

    @Test
    void rejectsJndiDatasourceOverride() {

        MockEnvironment environment = validEnvironment()
                .withProperty(
                        "spring.datasource.jndi-name", "jdbc/unsafe");

        assertBlocked(environment, "spring.datasource.jndi-name");
    }
}