package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.InternalServiceSecurityConfig;
import com.sangam.sangamdairybackend.dto.ProductUpdateRequest;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.dto.ProductRequest;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.service.ProductWriteService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalProductController.class)
@Import(InternalServiceSecurityConfig.class)
@TestPropertySource(properties = {
    "INTERNAL_SERVICE_JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class InternalProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductRepository productRepository;

    @MockitoBean
    private ProductWriteService productWriteService;

    private org.springframework.security.core.authority.SimpleGrantedAuthority authority(
            String scope) {
        return new org.springframework.security.core.authority.SimpleGrantedAuthority(
            "SCOPE_" + scope
        );
    }

    private Product sampleProduct() {
        Product product = new Product();
        product.setId(1L);
        product.setName("Full Cream Milk");
        product.setCategory("Milk");
        product.setPackSize("500 ML");
        product.setPrice(35.0);
        product.setStockQuantity(100);
        product.setActive(true);
        product.setImage("https://example.com/milk.jpg");
        product.setDescription("Fresh milk");
        return product;
    }

    @Test
    void rejectsRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/products"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsGetAllProductsWithReadScope() throws Exception {
        when(productRepository.findAll()).thenReturn(List.of(sampleProduct()));

        mockMvc.perform(get("/api/internal/products")
                .with(jwt().authorities(authority("products:read"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Full Cream Milk"))
            .andExpect(jsonPath("$[0].image").value("https://example.com/milk.jpg"));
    }

    @Test
    void rejectsGetAllProductsWithWrongScope() throws Exception {
        mockMvc.perform(get("/api/internal/products")
                .with(jwt().authorities(authority("orders:read"))))
            .andExpect(status().isForbidden());

        verify(productRepository, never()).findAll();
    }

    @Test
    void allowsGetProductByIdWithReadScope() throws Exception {
        when(productRepository.findById(1L))
            .thenReturn(Optional.of(sampleProduct()));

        mockMvc.perform(get("/api/internal/products/1")
                .with(jwt().authorities(authority("products:read"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.name").value("Full Cream Milk"))
            .andExpect(jsonPath("$.image").value("https://example.com/milk.jpg"));
    }

    @Test
    void returnsNotFoundWhenProductDoesNotExist() throws Exception {
        when(productRepository.findById(999L))
            .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/internal/products/999")
                .with(jwt().authorities(authority("products:read"))))
            .andExpect(status().isNotFound());
    }

    @Test
    void createsProductWithValidRequestAndReturnsCreated() throws Exception {
        when(productRepository.existsByNormalizedIdentity(
                "Full Cream Milk", "Milk", "500 ML"))
            .thenReturn(false);

        when(productRepository.saveAndFlush(any(Product.class)))
            .thenAnswer(invocation -> {
                Product product = invocation.getArgument(0);
                product.setId(2L);
                return product;
            });

        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": " Full Cream Milk ",
                      "category": " Milk ",
                      "packSize": "500 ML",
                      "price": 35.0,
                      "image": "https://example.com/milk.jpg",
                      "description": "Fresh milk"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(2))
            .andExpect(jsonPath("$.name").value("Full Cream Milk"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.stockQuantity").value(100))
            .andExpect(jsonPath("$.image").value("https://example.com/milk.jpg"));

        verify(productRepository).saveAndFlush(any(Product.class));
    }

    @Test
    void rejectsProductWithInvalidPrice() throws Exception {
        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Invalid Milk",
                      "category": "Milk",
                      "packSize": "500 ML",
                      "price": 0
                    }
                    """))
            .andExpect(status().isBadRequest());

        verify(productRepository, never()).saveAndFlush(any(Product.class));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void rejectsDuplicateProduct() throws Exception {
        when(productRepository.existsByNormalizedIdentity(
                "Full Cream Milk", "Milk", "500 ML"))
            .thenReturn(true);

        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "packSize": "500 ML",
                      "price": 35.0
                    }
                    """))
            .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        org.springframework.http.MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error")
                        .value("Request conflicts with current data."))
                .andExpect(header().string(
                        "Cache-Control",
                        org.hamcrest.Matchers.containsString("no-store")));

        verify(productRepository, never()).saveAndFlush(any(Product.class));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void updatesProductWithWriteScope() throws Exception {
        Product existing = sampleProduct();

        when(productRepository.findById(1L))
            .thenReturn(Optional.of(existing));

        when(productRepository.existsByNormalizedIdentityExcludingId("Full Cream Milk", "Milk", "1 L", 1L))
            .thenReturn(false);

        Product updated = sampleProduct();
        updated.setPackSize("1 L");
        updated.setPrice(65.0);
        updated.setStockQuantity(50);
        updated.setImage("https://example.com/updated-milk.jpg");

        when(productWriteService.updateProduct(eq(1L), any(ProductUpdateRequest.class)))
            .thenReturn(Optional.of(updated));

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "packSize": "1 L",
                      "price": 65.0,
                      "stockQuantity": 50,
                      "active": true,
                      "image": "https://example.com/updated-milk.jpg"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.packSize").value("1 L"))
            .andExpect(jsonPath("$.price").value(65.0))
            .andExpect(jsonPath("$.image").value("https://example.com/updated-milk.jpg"));

        verify(productWriteService).updateProduct(eq(1L), any(ProductUpdateRequest.class));
    }

    @Test
    void softDeletesProductWithWriteScope() throws Exception {
        when(productWriteService.deactivateProduct(1L))
            .thenReturn(true);

        mockMvc.perform(delete("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write"))))
            .andExpect(status().isNoContent());

        verify(productWriteService).deactivateProduct(1L);
        verifyNoInteractions(productRepository);
    }

    @Test
    void rejectsCreateProductWithReadOnlyScope() throws Exception {
        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:read")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "price": 35.0
                    }
                    """))
            .andExpect(status().isForbidden());

        verify(productRepository, never()).saveAndFlush(any(Product.class));
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void rejectsProductCreationWithNegativeStock() throws Exception {

        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "packSize": "500 ML",
                      "price": 35.0,
                      "stockQuantity": -1
                    }
                    """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productRepository);
    }

    @Test
    void rejectsProductUpdateWithNegativeStock() throws Exception {

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "price": 35.0,
                      "stockQuantity": -5
                    }
                    """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productRepository);
        verifyNoInteractions(productWriteService);
    }

    @Test
    void rejectsProductUpdateWithMismatchedId() throws Exception {

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "id": 2,
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "price": 35.0
                    }
                    """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productRepository);
        verifyNoInteractions(productWriteService);
    }

    @Test
    void rejectsUpdateConflictingWithAnotherProduct() throws Exception {

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(sampleProduct()));

        when(productRepository.existsByNormalizedIdentityExcludingId(
                "Toned Milk", "Milk", "500 ML", 1L))
                .thenReturn(true);

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": " Toned Milk ",
                      "category": " Milk ",
                      "packSize": " 500 ML ",
                      "price": 30.0
                    }
                    """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        org.springframework.http.MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error")
                        .value("Request conflicts with current data."))
                .andExpect(header().string(
                        "Cache-Control",
                        org.hamcrest.Matchers.containsString("no-store")));

        verify(productRepository, never()).saveAndFlush(any(Product.class));
        verify(productRepository, never()).save(any(Product.class));
        verifyNoInteractions(productWriteService);
    }

    @Test
    void allowsUpdateWithoutChangingProductIdentity() throws Exception {

        Product existing = sampleProduct();

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(existing));

        when(productRepository.existsByNormalizedIdentityExcludingId(
                "Full Cream Milk", "Milk", "500 ML", 1L))
                .thenReturn(false);

        Product updated = sampleProduct();
        updated.setPrice(40.0);
        updated.setStockQuantity(0);

        when(productWriteService.updateProduct(eq(1L), any(ProductUpdateRequest.class)))
                .thenReturn(Optional.of(updated));

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "id": 1,
                      "name": " Full Cream Milk ",
                      "category": " Milk ",
                      "packSize": " 500 ML ",
                      "price": 40.0,
                      "stockQuantity": 0
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Full Cream Milk"))
                .andExpect(jsonPath("$.category").value("Milk"))
                .andExpect(jsonPath("$.packSize").value("500 ML"))
                .andExpect(jsonPath("$.price").value(40.0))
                .andExpect(jsonPath("$.stockQuantity").value(0));

        verify(productRepository)
                .existsByNormalizedIdentityExcludingId(
                        "Full Cream Milk", "Milk", "500 ML", 1L);
    }

    @Test
    void normalizesNullPackSizeDuringCreation() throws Exception {

        when(productRepository.existsByNormalizedIdentity(
                "Milk", "Dairy", ""))
                .thenReturn(false);

        when(productRepository.saveAndFlush(any(Product.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": " Milk ",
                      "category": " Dairy ",
                      "packSize": null,
                      "price": 30.0
                    }
                    """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Milk"))
                .andExpect(jsonPath("$.category").value("Dairy"))
                .andExpect(jsonPath("$.packSize").value(""));

        verify(productRepository)
                .existsByNormalizedIdentity("Milk", "Dairy", "");
    }

    @Test
    void normalizesBlankPackSizeDuringUpdate() throws Exception {

        Product existing = sampleProduct();

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(existing));

        when(productRepository.existsByNormalizedIdentityExcludingId(
                "Full Cream Milk", "Milk", "", 1L))
                .thenReturn(false);

        Product updated = sampleProduct();
        updated.setPackSize("");

        when(productWriteService.updateProduct(eq(1L), any(ProductUpdateRequest.class)))
                .thenReturn(Optional.of(updated));

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "packSize": "   ",
                      "price": 35.0
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packSize").value(""));

        verify(productRepository)
                .existsByNormalizedIdentityExcludingId(
                        "Full Cream Milk", "Milk", "", 1L);
    }

    @Test
    void rejectsProductCreationWithSuppliedId() throws Exception {

        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "id": 10,
                      "name": "Milk",
                      "category": "Dairy",
                      "price": 30.0
                    }
                    """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productRepository);
    }


    private org.springframework.dao.DataIntegrityViolationException
            databaseViolation(
                    String sqlState,
                    String constraintName) {

        org.hibernate.exception.ConstraintViolationException violation =
                mock(org.hibernate.exception.ConstraintViolationException.class);

        when(violation.getSQLState())
                .thenReturn(sqlState);

        when(violation.getConstraintName())
                .thenReturn(constraintName);

        return new org.springframework.dao.DataIntegrityViolationException(
                "Sensitive database details",
                violation);
    }

    @Test
    void rejectsDatabaseDuplicateDuringCreation() throws Exception {

        when(productRepository.existsByNormalizedIdentity(
                "Full Cream Milk", "Milk", "500 ML"))
                .thenReturn(false);

        var failure = databaseViolation(
                "23505",
                "uq_products_normalized_identity");

        when(productRepository.saveAndFlush(any(Product.class)))
                .thenThrow(failure);

        mockMvc.perform(post("/api/internal/products")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Full Cream Milk",
                      "category": "Milk",
                      "packSize": "500 ML",
                      "price": 35.0
                    }
                    """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        org.springframework.http.MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error")
                        .value("Request conflicts with current data."))
                .andExpect(header().string(
                        "Cache-Control",
                        org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString(
                                        "Sensitive database details"))))
                .andExpect(content().string(
                        org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString(
                                        "uq_products_normalized_identity"))));

        verify(productRepository)
                .saveAndFlush(any(Product.class));

        verify(productRepository, never())
                .save(any(Product.class));
    }

    @Test
    void rejectsDatabaseDuplicateDuringUpdate() throws Exception {

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(sampleProduct()));

        when(productRepository.existsByNormalizedIdentityExcludingId(
                "Toned Milk", "Milk", "500 ML", 1L))
                .thenReturn(false);

        var failure = databaseViolation(
                "23505",
                "uq_products_normalized_identity");

        when(productWriteService.updateProduct(eq(1L), any(ProductUpdateRequest.class)))
                .thenThrow(failure);

        mockMvc.perform(put("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Toned Milk",
                      "category": "Milk",
                      "packSize": "500 ML",
                      "price": 30.0
                    }
                    """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        org.springframework.http.MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error")
                        .value("Request conflicts with current data."))
                .andExpect(header().string(
                        "Cache-Control",
                        org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString(
                                        "Sensitive database details"))))
                .andExpect(content().string(
                        org.hamcrest.Matchers.not(
                                org.hamcrest.Matchers.containsString(
                                        "uq_products_normalized_identity"))));

        verify(productWriteService)
                .updateProduct(eq(1L), any(ProductUpdateRequest.class));

        verify(productRepository, never())
                .saveAndFlush(any(Product.class));

        verify(productRepository, never())
                .save(any(Product.class));
    }

    @Test
    void doesNotMisclassifyUnrelatedUniqueViolation() {

        when(productRepository.existsByNormalizedIdentity(
                "Full Cream Milk", "Milk", "500 ML"))
                .thenReturn(false);

        var failure = databaseViolation(
                "23505",
                "products_pkey");

        when(productRepository.saveAndFlush(any(Product.class)))
                .thenThrow(failure);

        Product product = sampleProduct();
        product.setId(null);

        InternalProductController controller =
                new InternalProductController(productRepository, productWriteService);

        var thrown = org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> controller.createProduct(new ProductRequest(
                        product.getId(),
                        product.getName(),
                        product.getCategory(),
                        product.getPackSize(),
                        product.getPrice(),
                        product.getStockQuantity(),
                        product.getActive(),
                        product.getDescription(),
                        product.getImage(),
                        product.getFat(),
                        product.getSnf(),
                        product.getShelfLife(),
                        product.getStorage(),
                        product.getVariants())));

        org.junit.jupiter.api.Assertions.assertSame(
                failure,
                thrown);
    }

    @Test
    void doesNotMisclassifyProductCheckConstraintViolation() {

        when(productRepository.existsByNormalizedIdentity(
                "Full Cream Milk", "Milk", "500 ML"))
                .thenReturn(false);

        var failure = databaseViolation(
                "23514",
                "ck_products_price_positive_finite");

        when(productRepository.saveAndFlush(any(Product.class)))
                .thenThrow(failure);

        Product product = sampleProduct();
        product.setId(null);

        InternalProductController controller =
                new InternalProductController(productRepository, productWriteService);

        var thrown = org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> controller.createProduct(new ProductRequest(
                        product.getId(),
                        product.getName(),
                        product.getCategory(),
                        product.getPackSize(),
                        product.getPrice(),
                        product.getStockQuantity(),
                        product.getActive(),
                        product.getDescription(),
                        product.getImage(),
                        product.getFat(),
                        product.getSnf(),
                        product.getShelfLife(),
                        product.getStorage(),
                        product.getVariants())));

        org.junit.jupiter.api.Assertions.assertSame(
                failure,
                thrown);
    }

}