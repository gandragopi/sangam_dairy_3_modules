package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductRepository productRepository;

    public ProductController(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @GetMapping({"", "/"})
    public List<Product> getProducts(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(required = false) Boolean all
    ) {
        if (category != null && !category.trim().isEmpty()) {
            return productRepository.findByCategoryAndActiveTrue(
                    category.trim());
        }

        return productRepository.findActiveProducts();
    }

    @GetMapping("/all")
    public List<Product> getAllProducts() {
        return productRepository.findActiveProducts();
    }

    @GetMapping("/active")
    public List<Product> getActiveProducts() {
        return productRepository.findActiveProducts();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProductById(
            @PathVariable Long id) {

        return productRepository.findById(id)
                .filter(item -> Boolean.TRUE.equals(item.getActive()))
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/category/{category}")
    public List<Product> getProductsByCategory(
            @PathVariable String category) {

        return productRepository.findByCategoryAndActiveTrue(category);
    }
}
