package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.entity.Banner;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.repository.BannerRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
        initializers = TestDatabaseSafetyInitializer.class
)
@Transactional
class PublicApiSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private BannerRepository bannerRepository;

    private Product activeProduct;
    private Product inactiveProduct;
    private Banner activeBanner;
    private Banner inactiveBanner;

    private String category;

    @BeforeEach
    void prepareFixtures() {

        category = "SECURITY-" + UUID.randomUUID();

        activeProduct = createProduct(true);
        inactiveProduct = createProduct(false);

        activeBanner = createBanner(true);
        inactiveBanner = createBanner(false);
    }

    private Product createProduct(boolean active) {

        Product product = new Product();

        product.setName("Security test " + UUID.randomUUID());
        product.setCategory(category);
        product.setPackSize("500ml");
        product.setPrice(50.0);
        product.setStockQuantity(10);
        product.setActive(active);

        return productRepository.saveAndFlush(product);
    }

    private Banner createBanner(boolean active) {

        Banner banner = new Banner();

        banner.setId("BAN-" + UUID.randomUUID());
        banner.setTitle("Security test banner");
        banner.setImageUrl("https://example.com/banner.png");
        banner.setActive(active);

        return bannerRepository.saveAndFlush(banner);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/products",
            "/api/products/all",
            "/api/products/active",
            "/api/products?all=true",
            "/api/products?active=false",
            "/api/products?activeOnly=false"
    })
    void publicProductListsExcludeInactiveProducts(String path)
            throws Exception {

        mockMvc.perform(get(path))

                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$[*].id",
                        hasItem(activeProduct.getId().intValue())
                ))
                .andExpect(jsonPath(
                        "$[*].id",
                        not(hasItem(inactiveProduct.getId().intValue()))
                ));
    }

    @Test
    void publicCategoryPathExcludesInactiveProducts()
            throws Exception {

        mockMvc.perform(get(
                        "/api/products/category/{category}",
                        category
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id")
                        .value(activeProduct.getId()));
    }

    @Test
    void publicCategoryQueryExcludesInactiveProducts()
            throws Exception {

        mockMvc.perform(get("/api/products")
                        .param("category", category)
                        .param("all", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id")
                        .value(activeProduct.getId()));
    }

    @Test
    void publicCanReadActiveProduct() throws Exception {

        mockMvc.perform(get(
                        "/api/products/{id}",
                        activeProduct.getId()
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void publicCannotReadInactiveProduct() throws Exception {

        mockMvc.perform(get(
                        "/api/products/{id}",
                        inactiveProduct.getId()
                ))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicBannerListExcludesInactiveBanners()
            throws Exception {

        mockMvc.perform(get("/api/banners"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$[*].id",
                        hasItem(activeBanner.getId())
                ))
                .andExpect(jsonPath(
                        "$[*].id",
                        not(hasItem(inactiveBanner.getId()))
                ));
    }

    @Test
    void publicCanReadActiveBanner() throws Exception {

        mockMvc.perform(get(
                        "/api/banners/{id}",
                        activeBanner.getId()
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void publicCannotReadInactiveBanner() throws Exception {

        mockMvc.perform(get(
                        "/api/banners/{id}",
                        inactiveBanner.getId()
                ))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/api/products",
            "PUT,/api/products/1",
            "DELETE,/api/products/1",
            "PATCH,/api/products/1",
            "POST,/api/banners",
            "PUT,/api/banners/BAN-TEST",
            "DELETE,/api/banners/BAN-TEST",
            "PATCH,/api/banners/BAN-TEST",
            "POST,/api/offers",
            "PUT,/api/offers/1",
            "DELETE,/api/offers/1"
    })
    void publicManagementWritesAreDenied(
            String method,
            String path) throws Exception {

        mockMvc.perform(request(
                        HttpMethod.valueOf(method),
                        path
                )
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))

                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/products/admin",
            "/api/products/admin/all",
            "/api/unknown-security-test",
            "/api/auth/unknown",
            "/api/customer/unknown",
            "/actuator/env",
            "/actuator/configprops",
            "/v3/api-docs"
    })
    void nonAllowlistedEndpointsAreDenied(String path)
            throws Exception {

        int expectedStatus = path.equals("/api/customer/unknown")
                ? 401
                : 403;

        mockMvc.perform(get(path))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/health",
            "/api/offers"
    })
    void approvedPublicEndpointsRemainAccessible(String path)
            throws Exception {

        mockMvc.perform(get(path))
                .andExpect(status().isOk());
    }

    @Test
    void malformedProductIdReturnsSanitizedError()
            throws Exception {

        mockMvc.perform(get("/api/products/invalid-secret-marker"))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("Invalid request."))
                .andExpect(content().string(
                        not(containsString("invalid-secret-marker"))
                ));
    }

    @Test
    void malformedAuthenticationJsonReturnsSanitizedError()
            throws Exception {

        mockMvc.perform(post("/api/auth/login-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-secret-marker"))

                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invalid authentication request."))
                .andExpect(header().string(
                        "Cache-Control",
                        containsString("no-store")
                ))
                .andExpect(content().string(
                        not(containsString("invalid-secret-marker"))
                ));
    }
}
