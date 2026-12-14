package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.InternalServiceSecurityConfig;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.ProductRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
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

    @MockBean
    private ProductRepository productRepository;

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
        when(productRepository.existsByNameIgnoreCaseAndCategoryIgnoreCaseAndPackSizeIgnoreCase(
                "Full Cream Milk", "Milk", "500 ML"))
            .thenReturn(false);

        when(productRepository.save(any(Product.class)))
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

        verify(productRepository).save(any(Product.class));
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

        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void rejectsDuplicateProduct() throws Exception {
        when(productRepository.existsByNameIgnoreCaseAndCategoryIgnoreCaseAndPackSizeIgnoreCase(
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
            .andExpect(status().isConflict());

        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void updatesProductWithWriteScope() throws Exception {
        Product existing = sampleProduct();

        when(productRepository.findById(1L))
            .thenReturn(Optional.of(existing));

        when(productRepository.existsByNameIgnoreCaseAndCategoryIgnoreCaseAndPackSizeIgnoreCase(
                "Full Cream Milk", "Milk", "1 L"))
            .thenReturn(false);

        when(productRepository.save(any(Product.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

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

        verify(productRepository).save(any(Product.class));
    }

    @Test
    void softDeletesProductWithWriteScope() throws Exception {
        Product existing = sampleProduct();

        when(productRepository.findById(1L))
            .thenReturn(Optional.of(existing));

        when(productRepository.save(any(Product.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(delete("/api/internal/products/1")
                .with(jwt().authorities(authority("products:write"))))
            .andExpect(status().isNoContent());

        verify(productRepository).save(argThat(product ->
            Boolean.FALSE.equals(product.getActive())
        ));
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

        verify(productRepository, never()).save(any(Product.class));
    }
}