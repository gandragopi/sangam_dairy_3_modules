package com.sangam.sangamdairybackend;

import com.sangam.sangamdairybackend.service.ProductCatalogImportService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;

@Component
@Profile("local & !prod")
@ConditionalOnProperty(
        name = "app.seed.products.enabled",
        havingValue = "true",
        matchIfMissing = false
)
public class ProductDataLoader implements CommandLineRunner {

    private static final Logger log =
            LoggerFactory.getLogger(ProductDataLoader.class);

    private final ProductCatalogImportService catalogImportService;

    public ProductDataLoader(
            ProductCatalogImportService catalogImportService) {

        this.catalogImportService = catalogImportService;
    }

    @Override
    public void run(String... args) throws Exception {

        ClassPathResource resource =
                new ClassPathResource("products.json");

        if (!resource.exists()) {

            return;
        }

        ProductCatalogImportService.ImportResult result;

        try (InputStream inputStream =
                     resource.getInputStream()) {

            result = catalogImportService.importCatalog(
                    inputStream);
        }

        log.info(
                "Product import complete. Inserted: {}, skipped existing: {}",
                result.inserted(),
                result.skipped());
    }
}
