package com.sangam.sangamdairybackend.config;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.ServletRequestPathUtils;

import static org.junit.jupiter.api.Assertions.*;

class ProductionCorsConfigTest {

    private static final String CUSTOMER_ORIGIN =
            "https://customer.example.com";

    private static final String SECOND_ORIGIN =
            "https://shop.example.com";

    private static final String LOCAL_ORIGINS =
            "http://localhost:[*],"
            + "http://127.0.0.1:[*],"
            + "https://localhost:[*],"
            + "https://127.0.0.1:[*]";

    private final CorsConfig corsConfig = new CorsConfig();

    private UrlBasedCorsConfigurationSource source(
            String profile,
            String origins) {

        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);

        return corsConfig.corsConfigurationSource(
                origins, environment);
    }

    private CorsConfiguration configuration(
            UrlBasedCorsConfigurationSource source,
            String path) {

        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", path);

        ServletRequestPathUtils.parseAndCache(request);

        return source.getCorsConfiguration(request);
    }

    private CorsConfiguration productionConfiguration() {

        return configuration(
                source("prod",
                        CUSTOMER_ORIGIN + "," + SECOND_ORIGIN),
                "/api/products");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://customer.example.com",
            "https://shop.example.com"
    })
    void shouldAllowApprovedProductionOrigins(String origin) {

        assertEquals(origin,
                productionConfiguration().checkOrigin(origin));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://unapproved.example.com",
            "http://customer.example.com",
            "http://localhost:3000",
            "https://localhost:3000",
            "http://127.0.0.1:3000",
            "https://customer.example.com:8443",
            "https://test.customer.example.com",
            "https://customer.example.com.attacker.example",
            "null"
    })
    void shouldRejectUnapprovedProductionOrigins(String origin) {

        assertNull(
                productionConfiguration().checkOrigin(origin));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "*",
            "https://*.example.com",
            "http://customer.example.com",
            "https://localhost",
            "https://127.0.0.1",
            "https://[::1]",
            "https://0.0.0.0",
            "https://customer.example.com/path",
            "https://customer.example.com?test=1",
            "https://customer.example.com#fragment",
            "https://user@customer.example.com",
            "https://customer.example.com:0",
            "https://customer.example.com:65536",
            "not-a-url"
    })
    void shouldRejectInvalidProductionConfiguration(String origin) {

        assertThrows(
                IllegalStateException.class,
                () -> source("prod", origin));
    }

    @Test
    void shouldUseExactProductionOrigins() {

        CorsConfiguration configuration =
                productionConfiguration();

        assertEquals(
                List.of(CUSTOMER_ORIGIN, SECOND_ORIGIN),
                configuration.getAllowedOrigins());

        assertTrue(
                configuration.getAllowedOriginPatterns() == null
                || configuration.getAllowedOriginPatterns().isEmpty());
    }

    @Test
    void shouldTrimAndDeduplicateOrigins() {

        CorsConfiguration configuration = configuration(
                source("prod",
                        " " + CUSTOMER_ORIGIN + " , "
                        + SECOND_ORIGIN + ","
                        + CUSTOMER_ORIGIN),
                "/api/products");

        assertEquals(
                List.of(CUSTOMER_ORIGIN, SECOND_ORIGIN),
                configuration.getAllowedOrigins());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://localhost:3000",
            "http://localhost:54321",
            "http://127.0.0.1:4200",
            "https://localhost:3000",
            "https://127.0.0.1:4200"
    })
    void shouldAllowLocalFlutterOrigins(String origin) {

        CorsConfiguration configuration = configuration(
                source("local", LOCAL_ORIGINS),
                "/api/products");

        assertEquals(origin, configuration.checkOrigin(origin));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://external.example.com",
            "https://external.example.com",
            "http://localhost.attacker.example:3000"
    })
    void shouldRejectUnapprovedLocalOrigins(String origin) {

        CorsConfiguration configuration = configuration(
                source("local", LOCAL_ORIGINS),
                "/api/products");

        assertNull(configuration.checkOrigin(origin));
    }

    @Test
    void shouldRejectUnrestrictedLocalWildcard() {

        assertThrows(
                IllegalStateException.class,
                () -> source("local", "*"));
    }

    @Test
    void shouldRejectProductionLocalProfileCombination() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("prod", "local");

        assertThrows(
                IllegalStateException.class,
                () -> corsConfig.corsConfigurationSource(
                        LOCAL_ORIGINS, environment));
    }

    @Test
    void shouldRejectCrossOriginRequestsWithEmptyTestOrigins() {

        CorsConfiguration configuration = configuration(
                source("test", ""),
                "/api/products");

        assertNull(configuration.checkOrigin(CUSTOMER_ORIGIN));
    }

    @Test
    void shouldAllowRequiredHttpMethods() {

        assertEquals(
                List.of("GET", "POST", "PUT", "PATCH",
                        "DELETE", "OPTIONS"),
                productionConfiguration().getAllowedMethods());
    }

    @Test
    void shouldRejectTraceMethod() {

        assertNull(
                productionConfiguration()
                        .checkHttpMethod(HttpMethod.TRACE));
    }

    @Test
    void shouldAllowRequiredRequestHeaders() {

        assertEquals(
                List.of("Authorization", "Content-Type", "Accept"),
                productionConfiguration().getAllowedHeaders());
    }

    @Test
    void shouldRejectUnapprovedRequestHeader() {

        assertNull(
                productionConfiguration()
                        .checkHeaders(List.of("X-Unapproved-Header")));
    }

    @Test
    void shouldDisableCredentialedCors() {

        assertEquals(Boolean.FALSE,
                productionConfiguration().getAllowCredentials());
    }

    @Test
    void shouldConfigurePreflightCacheDuration() {

        assertEquals(Long.valueOf(3600),
                productionConfiguration().getMaxAge());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/auth/login-password",
            "/api/products",
            "/api/customers/CUST-123",
            "/api/customer/profile",
            "/api/orders",
            "/api/payments"
    })
    void shouldRegisterCorsForCustomerApiPaths(String path) {

        assertNotNull(configuration(
                source("prod", CUSTOMER_ORIGIN), path));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/internal/products",
            "/api/internal/orders",
            "/api/internal/customers",
            "/api/internal/banners",
            "/api/internal/support/tickets"
    })
    void shouldRejectBrowserOriginsForInternalApis(String path) {

        CorsConfiguration configuration = configuration(
                source("prod", CUSTOMER_ORIGIN), path);

        assertNotNull(configuration);

        assertNull(configuration.checkOrigin(CUSTOMER_ORIGIN));
    }

    @Test
    void shouldNotRegisterCorsOutsideApiPaths() {

        assertNull(configuration(
                source("prod", CUSTOMER_ORIGIN),
                "/swagger-ui/index.html"));
    }

    private MockHttpServletRequest preflight(
            String path,
            String origin,
            String method,
            String headers) {

        MockHttpServletRequest request =
                new MockHttpServletRequest("OPTIONS", path);

        request.setScheme("https");
        request.setSecure(true);
        request.setServerName("backend.example.com");
        request.setServerPort(443);

        request.addHeader(HttpHeaders.ORIGIN, origin);

        request.addHeader(
                HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                method);

        request.addHeader(
                HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                headers);

        ServletRequestPathUtils.parseAndCache(request);

        return request;
    }

    @Test
    void shouldAcceptApprovedProductionPreflight()
            throws Exception {

        MockHttpServletRequest request = preflight(
                "/api/products",
                CUSTOMER_ORIGIN,
                "GET",
                "Authorization, Content-Type");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        boolean accepted = new DefaultCorsProcessor()
                .processRequest(
                        productionConfiguration(),
                        request,
                        response);

        assertTrue(accepted);
        assertEquals(200, response.getStatus());

        assertEquals(CUSTOMER_ORIGIN,
                response.getHeader(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        assertNull(response.getHeader(
                HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void shouldRejectUnapprovedProductionPreflight()
            throws Exception {

        assertRejectedPreflight(
                "/api/products",
                "https://unapproved.example.com",
                "GET",
                "Authorization");
    }

    @Test
    void shouldRejectHttpOriginPreflight()
            throws Exception {

        assertRejectedPreflight(
                "/api/products",
                "http://customer.example.com",
                "GET",
                "Authorization");
    }

    @Test
    void shouldRejectUnsupportedMethodPreflight()
            throws Exception {

        assertRejectedPreflight(
                "/api/products",
                CUSTOMER_ORIGIN,
                "TRACE",
                "Authorization");
    }

    @Test
    void shouldRejectUnsupportedHeaderPreflight()
            throws Exception {

        assertRejectedPreflight(
                "/api/products",
                CUSTOMER_ORIGIN,
                "GET",
                "X-Unapproved-Header");
    }

    @Test
    void shouldRejectInternalApiBrowserPreflight()
            throws Exception {

        assertRejectedPreflight(
                "/api/internal/products",
                CUSTOMER_ORIGIN,
                "GET",
                "Authorization");
    }

    @Test
    void shouldAllowInternalRequestWithoutOrigin()
            throws Exception {

        String path = "/api/internal/products";

        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", path);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        boolean accepted = new DefaultCorsProcessor()
                .processRequest(
                        configuration(
                                source("prod", CUSTOMER_ORIGIN),
                                path),
                        request,
                        response);

        assertTrue(accepted);

        assertNull(response.getHeader(
                HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void shouldAcceptLocalFlutterPreflight()
            throws Exception {

        String origin = "http://localhost:54321";

        MockHttpServletRequest request = preflight(
                "/api/products",
                origin,
                "GET",
                "Authorization");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        boolean accepted = new DefaultCorsProcessor()
                .processRequest(
                        configuration(
                                source("local", LOCAL_ORIGINS),
                                "/api/products"),
                        request,
                        response);

        assertTrue(accepted);
        assertEquals(200, response.getStatus());

        assertEquals(origin,
                response.getHeader(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private void assertRejectedPreflight(
            String path,
            String origin,
            String method,
            String headers) throws Exception {

        MockHttpServletRequest request =
                preflight(path, origin, method, headers);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        boolean accepted = new DefaultCorsProcessor()
                .processRequest(
                        configuration(
                                source("prod", CUSTOMER_ORIGIN),
                                path),
                        request,
                        response);

        assertFalse(accepted);
        assertEquals(403, response.getStatus());

        assertNull(response.getHeader(
                HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}