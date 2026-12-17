package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.HttpHeaders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "app.cors.allowed-origin-patterns=https://customer.example.com",
    "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test",
    "spring.datasource.username=sangam_dairy_customer_security_test_user",
    "spring.datasource.password=${CUSTOMER_SECURITY_TEST_DB_PASSWORD}",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "spring.flyway.clean-disabled=true",
    "spring.flyway.validate-on-migrate=true",
    "spring.flyway.baseline-on-migrate=false",
    "spring.flyway.out-of-order=false",
    "spring.sql.init.mode=never",
    "app.mail.enabled=false",
    "app.seed.products.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(
    initializers = TestDatabaseSafetyInitializer.class
)
class CorsSecurityIntegrationTest {

    private static final String APPROVED_ORIGIN =
            "https://customer.example.com";

    private static final String REJECTED_ORIGIN =
            "https://unapproved.example.com";

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/products",
        "/api/customers/CUST-TEST"
    })
    void allowsApprovedCustomerPreflight(String path)
            throws Exception {

        mockMvc.perform(options(path)
                .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN)
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                    "GET")
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                    "Authorization, Content-Type"))

                .andExpect(status().isOk())
                .andExpect(header().string(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                    APPROVED_ORIGIN))
                .andExpect(header().doesNotExist(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void allowsApprovedLoginPreflight() throws Exception {

        mockMvc.perform(options("/api/auth/login-password")
                .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN)
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                    "POST")
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                    "Content-Type"))

                .andExpect(status().isOk())
                .andExpect(header().string(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                    APPROVED_ORIGIN));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/products",
        "/api/customers/CUST-TEST"
    })
    void rejectsUnapprovedCustomerPreflight(String path)
            throws Exception {

        mockMvc.perform(options(path)
                .header(HttpHeaders.ORIGIN, REJECTED_ORIGIN)
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                    "GET"))

                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/internal/products",
        "/api/internal/orders",
        "/api/internal/customers",
        "/api/internal/banners",
        "/api/internal/support/tickets"
    })
    void rejectsInternalApiBrowserPreflight(String path)
            throws Exception {

        mockMvc.perform(options(path)
                .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN)
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                    "GET")
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                    "Authorization"))

                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/internal/products",
        "/api/internal/orders",
        "/api/internal/customers",
        "/api/internal/banners",
        "/api/internal/support/tickets"
    })
    void internalApisStillRequireAuthentication(String path)
            throws Exception {

        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/internal/products",
        "/api/internal/support/tickets",
        "/api/customers/CUST-TEST"
    })
    void rejectsInvalidBearerToken(String path)
            throws Exception {

        mockMvc.perform(get(path)
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer invalid-test-token"))

                .andExpect(status().isUnauthorized());
    }

    @Test
    void approvedOriginDoesNotBypassCustomerAuthentication()
            throws Exception {

        mockMvc.perform(get("/api/customers/CUST-TEST")
                .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN))

                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                    APPROVED_ORIGIN));
    }

    @Test
    void rejectsUnapprovedOriginOnActualRequest()
            throws Exception {

        mockMvc.perform(get("/api/products")
                .header(HttpHeaders.ORIGIN, REJECTED_ORIGIN))

                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void rejectsUnapprovedPreflightHeader()
            throws Exception {

        mockMvc.perform(options("/api/products")
                .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN)
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                    "GET")
                .header(
                    HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                    "X-Unapproved-Header"))

                .andExpect(status().isForbidden());
    }

    @Test
    void approvedOriginCanReadRateLimitResponse()
            throws Exception {

        String clientAddress = "192.0.2.210";

        for (int i = 0; i < 60; i++) {

            mockMvc.perform(post("/api/auth/login-password")
                    .with(request -> {
                        request.setRemoteAddr(clientAddress);
                        return request;
                    })
                    .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN)
                    .contentType("application/json")
                    .content("{"))

                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/api/auth/login-password")
                .with(request -> {
                    request.setRemoteAddr(clientAddress);
                    return request;
                })
                .header(HttpHeaders.ORIGIN, APPROVED_ORIGIN)
                .contentType("application/json")
                .content("{"))

                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        APPROVED_ORIGIN))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        org.hamcrest.Matchers.containsString(
                                "Retry-After")))
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void unapprovedOriginCannotAccessAuthentication()
            throws Exception {

        mockMvc.perform(post("/api/auth/login-password")
                .header(HttpHeaders.ORIGIN, REJECTED_ORIGIN)
                .contentType("application/json")
                .content("{"))

                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
