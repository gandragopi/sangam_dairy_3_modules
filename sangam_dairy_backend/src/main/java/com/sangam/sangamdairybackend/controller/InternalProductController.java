
package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.ProductRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/internal/products")
public class InternalProductController {

    private final ProductRepository productRepository;

    public InternalProductController(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @GetMapping
    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProductById(@PathVariable Long id) {
        return productRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> createProduct(@RequestBody Product product) {

        if (product.getId() != null) {
            return ResponseEntity.badRequest()
                    .body("Product ID must not be provided.");
        }

        if (!isValid(product)) {
            return ResponseEntity.badRequest()
                    .body("Name, category and positive price are required.");
        }

        String packSize = normalizePackSize(product.getPackSize());

        if (productRepository.existsByNameIgnoreCaseAndCategoryIgnoreCaseAndPackSizeIgnoreCase(
                product.getName().trim(),
                product.getCategory().trim(),
                packSize)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("Product with same name, category and pack size already exists.");
        }

        product.setName(product.getName().trim());
        product.setCategory(product.getCategory().trim());
        product.setPackSize(packSize);

        if (product.getActive() == null) {
            product.setActive(true);
        }

        if (product.getStockQuantity() == null) {
            product.setStockQuantity(100);
        }

        Product saved = productRepository.save(product);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateProduct(
            @PathVariable Long id,
            @RequestBody Product details) {

        if (!isValid(details)) {
            return ResponseEntity.badRequest()
                    .body("Name, category and positive price are required.");
        }

        return productRepository.findById(id)
                .map(existing -> {

                    String name = details.getName().trim();
                    String category = details.getCategory().trim();
                    String packSize = normalizePackSize(details.getPackSize());

                    boolean duplicate =
                            productRepository.existsByNameIgnoreCaseAndCategoryIgnoreCaseAndPackSizeIgnoreCase(
                                    name, category, packSize)
                            && !(existing.getName().equalsIgnoreCase(name)
                                    && existing.getCategory().equalsIgnoreCase(category)
                                    && normalizePackSize(existing.getPackSize())
                                            .equalsIgnoreCase(packSize));

                    if (duplicate) {
                        return ResponseEntity.status(HttpStatus.CONFLICT)
                                .body("Another product with same name, category and pack size exists.");
                    }

                    existing.setName(name);
                    existing.setCategory(category);
                    existing.setPackSize(details.getPackSize());
                    existing.setPrice(details.getPrice());

                    if (details.getStockQuantity() != null) {
                        existing.setStockQuantity(details.getStockQuantity());
                    }

                    if (details.getActive() != null) {
                        existing.setActive(details.getActive());
                    }

                    existing.setDescription(details.getDescription());
                    existing.setImage(details.getImage());
                    existing.setFat(details.getFat());
                    existing.setSnf(details.getSnf());
                    existing.setShelfLife(details.getShelfLife());
                    existing.setStorage(details.getStorage());
                    existing.setVariants(details.getVariants());

                    return ResponseEntity.ok(productRepository.save(existing));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteProduct(@PathVariable Long id) {

        return productRepository.findById(id)
                .map(product -> {
                    product.setActive(false);
                    productRepository.save(product);
                    return ResponseEntity.noContent().build();
                })
                .orElse(ResponseEntity.notFound().build());
    }

    private boolean isValid(Product product) {
        return product != null
                && product.getName() != null
                && !product.getName().isBlank()
                && product.getCategory() != null
                && !product.getCategory().isBlank()
                && product.getPrice() != null
                && Double.isFinite(product.getPrice())
                && product.getPrice() > 0;
    }

    private String normalizePackSize(String packSize) {
        return packSize == null ? "" : packSize.trim();
    }
}
