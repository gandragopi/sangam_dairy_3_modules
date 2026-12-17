package com.sangam.sangamdairybackend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.util.ProductIdentity;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;

@Service
@Profile("(local | test) & !prod")
public class ProductCatalogImportService {

    private final ProductRepository productRepository;
    private final ObjectMapper objectMapper;
    private final ProductCatalogLockService catalogLockService;

    public ProductCatalogImportService(
            ProductRepository productRepository,
            ObjectMapper objectMapper,
            ProductCatalogLockService catalogLockService) {

        this.productRepository = productRepository;
        this.objectMapper = objectMapper;
        this.catalogLockService = catalogLockService;
    }

    public record ImportResult(
            int inserted,
            int skipped) {
    }

    @Transactional(rollbackFor = Exception.class)
    public ImportResult importCatalog(
            InputStream inputStream) throws Exception {

        if (inputStream == null) {

            throw new IllegalArgumentException(
                    "Product catalog input is required.");
        }

        JsonNode products =
                objectMapper.readTree(inputStream);

        if (products == null || !products.isArray()) {

            throw new IllegalStateException(
                    "Product seed data must be a JSON array.");
        }

        catalogLockService.acquireCatalogLock();

        int inserted = 0;
        int skipped = 0;

        for (JsonNode item : products) {

            if (!item.isObject()) {

                throw new IllegalStateException(
                        "Product seed entries must be JSON objects.");
            }

            String name = ProductIdentity.normalizeName(
                    text(item, "name"));

            String category = ProductIdentity.normalizeCategory(
                    text(item, "category"));

            String packSize = ProductIdentity.normalizePackSize(
                    text(item, "packSize"));

            JsonNode priceNode = item.get("price");

            if (name == null
                    || category == null
                    || priceNode == null
                    || !priceNode.isNumber()) {

                throw new IllegalStateException(
                        "Invalid required fields in product seed data.");
            }

            double price = priceNode.asDouble();

            if (!Double.isFinite(price) || price <= 0) {

                throw new IllegalStateException(
                        "Invalid price in product seed data.");
            }

            String snf = text(item, "snf");

            if (snf == null) {

                snf = text(item, "MSNF min");
            }

            JsonNode variantsNode = item.get("variants");

            String variants = null;

            if (variantsNode != null
                    && !variantsNode.isNull()) {

                variants = objectMapper.writeValueAsString(
                        variantsNode);
            }

            int affectedRows =
                    productRepository.insertSeedProductIfAbsent(
                            name,
                            category,
                            packSize,
                            price,
                            text(item, "image"),
                            text(item, "fat"),
                            snf,
                            text(item, "shelfLife"),
                            text(item, "storage"),
                            text(item, "description"),
                            100,
                            variants,
                            true
                    );

            if (affectedRows == 1) {

                inserted++;

            } else if (affectedRows == 0) {

                skipped++;

            } else {

                throw new IllegalStateException(
                        "Unexpected product seed insertion result.");
            }
        }

        return new ImportResult(inserted, skipped);
    }

    private String text(JsonNode node, String field) {

        JsonNode value = node.get(field);

        if (value == null || value.isNull()) {

            return null;
        }

        String result = value.asText();

        return result.isBlank() ? null : result;
    }
}
