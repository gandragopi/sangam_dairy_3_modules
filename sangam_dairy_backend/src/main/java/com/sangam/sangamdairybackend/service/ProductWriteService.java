package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.ProductUpdateRequest;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.util.ProductIdentity;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ProductWriteService {

    private final ProductRepository productRepository;

    public ProductWriteService(
            ProductRepository productRepository) {

        this.productRepository = productRepository;
    }

    @Transactional
    public Optional<Product> updateProduct(
            Long productId,
            Product details) {

        return executeProductUpdate(
                productId,
                details,
                true,
                true,
                true,
                true,
                true,
                true,
                true);
    }

    @Transactional
    public Optional<Product> updateProduct(
            Long productId,
            ProductUpdateRequest request) {

        return executeProductUpdate(
                productId,
                request.toProduct(),
                request.descriptionProvided(),
                request.imageProvided(),
                request.fatProvided(),
                request.snfProvided(),
                request.shelfLifeProvided(),
                request.storageProvided(),
                request.variantsProvided());
    }

    private Optional<Product> executeProductUpdate(
            Long productId,
            Product details,
            boolean descriptionProvided,
            boolean imageProvided,
            boolean fatProvided,
            boolean snfProvided,
            boolean shelfLifeProvided,
            boolean storageProvided,
            boolean variantsProvided) {

        int updatedRows =
                productRepository.updateProductDetails(
                        productId,
                        ProductIdentity.normalizeName(
                                details.getName()),
                        ProductIdentity.normalizeCategory(
                                details.getCategory()),
                        ProductIdentity.normalizePackSize(
                                details.getPackSize()),
                        details.getPrice(),
                        details.getStockQuantity(),
                        details.getActive(),
                        details.getDescription(),
                        details.getImage(),
                        details.getFat(),
                        details.getSnf(),
                        details.getShelfLife(),
                        details.getStorage(),
                        details.getVariants(),
                        descriptionProvided,
                        imageProvided,
                        fatProvided,
                        snfProvided,
                        shelfLifeProvided,
                        storageProvided,
                        variantsProvided);

        if (updatedRows == 0) {
            return Optional.empty();
        }

        if (updatedRows != 1) {
            throw new IllegalStateException(
                    "Unexpected product update count.");
        }

        return Optional.of(
                productRepository.findById(productId)
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Updated product could not be retrieved.")));
    }

    @Transactional
    public boolean deactivateProduct(Long productId) {

        int updatedRows =
                productRepository.deactivateProduct(productId);

        if (updatedRows < 0 || updatedRows > 1) {
            throw new IllegalStateException(
                    "Unexpected product deactivation count.");
        }

        return updatedRows == 1;
    }
}
