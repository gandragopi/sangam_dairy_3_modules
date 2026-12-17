package com.sangam.sangamdairybackend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sangam.sangamdairybackend.ProductDataLoader;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.service.ProductCatalogImportService;
import com.sangam.sangamdairybackend.service.ProductCatalogLockService;

import org.junit.jupiter.api.Test;

import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductCatalogProfileSecurityTest {

    @Test
    void localProfileWithExplicitSeedingEnablesLoader() {

        verifyProfiles(
                new String[]{"local"},
                "true",
                true,
                true);
    }

    @Test
    void localProfileWithDisabledSeedingExcludesLoader() {

        verifyProfiles(
                new String[]{"local"},
                "false",
                false,
                true);
    }

    @Test
    void localProfileWithoutSeedingPropertyExcludesLoader() {

        verifyProfiles(
                new String[]{"local"},
                null,
                false,
                true);
    }

    @Test
    void testProfileCannotEnableAutomaticSeeding() {

        verifyProfiles(
                new String[]{"test"},
                "true",
                false,
                true);
    }

    @Test
    void productionProfileExcludesAllCatalogComponents() {

        verifyProfiles(
                new String[]{"prod"},
                "true",
                false,
                false);
    }

    @Test
    void productionOverridesLocalCatalogActivation() {

        verifyProfiles(
                new String[]{"local", "prod"},
                "true",
                false,
                false);
    }

    @Test
    void productionOverridesTestCatalogActivation() {

        verifyProfiles(
                new String[]{"test", "prod"},
                "true",
                false,
                false);
    }

    @Test
    void localAndTestProfilesAllowExplicitLocalSeeding() {

        verifyProfiles(
                new String[]{"local", "test"},
                "true",
                true,
                true);
    }

    @Test
    void defaultProfileExcludesAllCatalogComponents() {

        verifyProfiles(
                new String[]{},
                "true",
                false,
                false);
    }

    private void verifyProfiles(
            String[] profiles,
            String seedEnabled,
            boolean loaderExpected,
            boolean servicesExpected) {

        ProductRepository repository =
                mock(ProductRepository.class);

        JdbcTemplate jdbcTemplate =
                mock(JdbcTemplate.class);

        try (var context =
                     new AnnotationConfigApplicationContext()) {

            var environment = context.getEnvironment();

            environment.getPropertySources()
                    .remove("systemProperties");

            environment.getPropertySources()
                    .remove("systemEnvironment");

            environment.setDefaultProfiles("default");

            environment.setActiveProfiles(profiles);

            Map<String, Object> properties =
                    new HashMap<>();

            if (seedEnabled != null) {

                properties.put(
                        "app.seed.products.enabled",
                        seedEnabled);
            }

            environment.getPropertySources().addFirst(
                    new MapPropertySource(
                            "catalog-profile-test",
                            properties));

            context.registerBean(
                    ProductRepository.class,
                    () -> repository);

            context.registerBean(
                    JdbcTemplate.class,
                    () -> jdbcTemplate);

            context.registerBean(
                    ObjectMapper.class,
                    () -> new ObjectMapper());

            context.register(
                    ProductDataLoader.class,
                    ProductCatalogImportService.class,
                    ProductCatalogLockService.class);

            context.refresh();

            assertEquals(
                    loaderExpected ? 1 : 0,
                    context.getBeansOfType(
                            ProductDataLoader.class).size());

            assertEquals(
                    servicesExpected ? 1 : 0,
                    context.getBeansOfType(
                            ProductCatalogImportService.class).size());

            assertEquals(
                    servicesExpected ? 1 : 0,
                    context.getBeansOfType(
                            ProductCatalogLockService.class).size());

            // Spring invokes the JdbcTemplate initialization lifecycle.
            // Permit only that interaction, not database operations.
            verify(jdbcTemplate, times(1)).afterPropertiesSet();

            verifyNoMoreInteractions(
                    repository,
                    jdbcTemplate);
        }
    }
}
