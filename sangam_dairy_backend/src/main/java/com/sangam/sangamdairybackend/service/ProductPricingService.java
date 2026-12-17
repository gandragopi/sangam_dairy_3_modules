package com.sangam.sangamdairybackend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.sangam.sangamdairybackend.entity.Product;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

@Service
public class ProductPricingService {

    private static final ObjectMapper OBJECT_MAPPER =
            new ObjectMapper()
                    .enable(
                            DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS
                    )
                    .enable(
                            DeserializationFeature.FAIL_ON_TRAILING_TOKENS
                    );

    public BigDecimal resolveProductPrice(
            Product product,
            String requestedPackSize) {

        if (product == null) {

            throw new IllegalArgumentException(
                    "Product is required");
        }

        if (!product.isActive()) {

            throw new IllegalArgumentException(
                    "Product is inactive");
        }

        if (requestedPackSize == null
                || requestedPackSize.isBlank()
                || requestedPackSize.length() > 255) {

            throw new IllegalArgumentException(
                    "Invalid product pack size");
        }

        String requested =
                normalizePackSize(requestedPackSize);

        if (requested.isEmpty()) {

            throw new IllegalArgumentException(
                    "Invalid product pack size");
        }

        String variants = product.getVariants();

        if (variants != null && !variants.isBlank()) {

            return resolveVariantPrice(
                    variants,
                    requested
            );
        }

        if (product.getPackSize() == null
                || !normalizePackSize(
                        product.getPackSize()
                ).equals(requested)) {

            throw new IllegalArgumentException(
                    "Invalid pack size or price for product");
        }

        Double price = product.getPrice();

        if (price == null
                || !Double.isFinite(price)
                || price <= 0) {

            throw new IllegalArgumentException(
                    "Invalid pack size or price for product");
        }

        return normalizePrice(
                BigDecimal.valueOf(price)
        );
    }

    private BigDecimal resolveVariantPrice(
            String variantJson,
            String requestedPackSize) {

        JsonNode variants;

        try {

            variants = OBJECT_MAPPER.readTree(
                    variantJson
            );

        } catch (Exception exception) {

            throw new IllegalArgumentException(
                    "Product variant data is invalid");
        }

        if (variants == null || !variants.isArray()) {

            throw new IllegalArgumentException(
                    "Product variant data is invalid");
        }

        BigDecimal matchedPrice = null;

        for (JsonNode variant : variants) {

            if (!variant.isObject()) {

                throw new IllegalArgumentException(
                        "Product variant data is invalid");
            }

            JsonNode packNode =
                    variant.hasNonNull("packSize")
                            ? variant.get("packSize")
                            : variant.get("label");

            if (packNode == null
                    || !packNode.isTextual()
                    || packNode.asText().isBlank()) {

                continue;
            }

            String variantPackSize =
                    normalizePackSize(
                            packNode.asText()
                    );

            if (!variantPackSize.equals(
                    requestedPackSize)) {

                continue;
            }

            if (matchedPrice != null) {

                throw new IllegalArgumentException(
                        "Duplicate product pack size");
            }

            JsonNode priceNode = variant.get("price");

            if (priceNode == null
                    || !priceNode.isNumber()) {

                throw new IllegalArgumentException(
                        "Invalid product variant price");
            }

            matchedPrice = normalizePrice(
                    priceNode.decimalValue()
            );
        }

        if (matchedPrice == null) {

            throw new IllegalArgumentException(
                    "Invalid pack size for product");
        }

        return matchedPrice;
    }

    private BigDecimal normalizePrice(
            BigDecimal price) {

        if (price == null || price.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Invalid product price");
        }

        BigDecimal normalized =
                price.setScale(
                        2,
                        RoundingMode.HALF_UP
                );

        if (normalized.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Invalid product price");
        }

        return normalized;
    }

    public String normalizePackSize(
            String packSize) {

        return packSize == null
                ? ""
                : packSize
                        .replaceAll("\\s+", "")
                        .toUpperCase(Locale.ROOT);
    }
}