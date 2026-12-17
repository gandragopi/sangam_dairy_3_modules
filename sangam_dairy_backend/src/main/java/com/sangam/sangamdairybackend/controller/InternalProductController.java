package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.dto.ProductRequest;
import com.sangam.sangamdairybackend.dto.ProductUpdateRequest;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.service.ProductWriteService;
import com.sangam.sangamdairybackend.util.ProductIdentity;
import com.sangam.sangamdairybackend.util.ProductDatabaseConflict;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/internal/products")
public class InternalProductController {

    private final ProductRepository productRepository;
    private final ProductWriteService productWriteService;

    public InternalProductController(
            ProductRepository productRepository,
            ProductWriteService productWriteService) {

        this.productRepository = productRepository;
        this.productWriteService = productWriteService;
    }

    @GetMapping
    public List<Product> getAllProducts() {

        return productRepository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProductById(
            @PathVariable Long id) {

        return productRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> createProduct(
            @RequestBody ProductRequest request) {

        Product product = request == null
                ? null
                : request.toProduct();

        if (product == null) {

            return ResponseEntity.badRequest()
                    .body("Product details are required.");
        }

        if (product.getId() != null) {

            return ResponseEntity.badRequest()
                    .body("Product ID must not be provided.");
        }

        if (!isValid(product)) {

            return ResponseEntity.badRequest()
                    .body("Name, category and positive price are required.");
        }

        if (hasInvalidStock(product)) {

            return ResponseEntity.badRequest()
                    .body("Stock quantity must not be negative.");
        }

        String name = ProductIdentity.normalizeName(
                product.getName());

        String category = ProductIdentity.normalizeCategory(
                product.getCategory());

        String packSize = ProductIdentity.normalizePackSize(
                product.getPackSize());

        if (productRepository.existsByNormalizedIdentity(
                name,
                category,
                packSize)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Request conflicts with current data.");
        }

        product.setName(name);
        product.setCategory(category);
        product.setPackSize(packSize);

        if (product.getActive() == null) {

            product.setActive(true);
        }

        if (product.getStockQuantity() == null) {

            product.setStockQuantity(100);
        }

        Product saved = saveProductWithConflictHandling(product);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateProduct(
            @PathVariable Long id,
            @RequestBody ProductUpdateRequest request) {

        Product details = request == null
                ? null
                : request.toProduct();

        if (!isValid(details)) {

            return ResponseEntity.badRequest()
                    .body("Name, category and positive price are required.");
        }

        if (details.getId() != null
                && !details.getId().equals(id)) {

            return ResponseEntity.badRequest()
                    .body("Product ID must match the requested product.");
        }

        if (hasInvalidStock(details)) {

            return ResponseEntity.badRequest()
                    .body("Stock quantity must not be negative.");
        }

        return productRepository.findById(id)
                .map(existing -> {

                    String name = ProductIdentity.normalizeName(
                            details.getName());

                    String category = ProductIdentity.normalizeCategory(
                            details.getCategory());

                    String packSize = ProductIdentity.normalizePackSize(
                            details.getPackSize());

                    boolean duplicate =
                            productRepository.existsByNormalizedIdentityExcludingId(
                                    name,
                                    category,
                                    packSize,
                                    id);

                    if (duplicate) {

                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Request conflicts with current data.");
                    }

                    try {

                        return productWriteService
                                .updateProduct(id, request)
                                .map(ResponseEntity::ok)
                                .orElse(ResponseEntity.notFound().build());

                    } catch (DataIntegrityViolationException exception) {

                        if (ProductDatabaseConflict.isDuplicateIdentity(exception)) {

                            throw new ResponseStatusException(
                                    HttpStatus.CONFLICT,
                                    "Request conflicts with current data.");
                        }

                        throw exception;
                    }

                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteProduct(
            @PathVariable Long id) {

        if (!productWriteService.deactivateProduct(id)) {

            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }


    private boolean isValid(Product product) {

        return product != null
                && ProductIdentity.normalizeName(
                        product.getName()) != null
                && ProductIdentity.normalizeCategory(
                        product.getCategory()) != null
                && product.getPrice() != null
                && Double.isFinite(product.getPrice())
                && product.getPrice() > 0;
    }

    private boolean hasInvalidStock(Product product) {

        return product.getStockQuantity() != null
                && product.getStockQuantity() < 0;
    }

    private Product saveProductWithConflictHandling(
            Product product) {

        try {

            return productRepository.saveAndFlush(product);

        } catch (DataIntegrityViolationException exception) {

            if (ProductDatabaseConflict.isDuplicateIdentity(exception)) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Request conflicts with current data.");
            }

            throw exception;
        }
    }
}
