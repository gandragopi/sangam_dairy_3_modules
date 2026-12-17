
package com.sangam.sangamdairybackend.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductionHttpsConfigTest {

    private FilterRegistrationBean<Filter> registration;

    private Filter filter;

    private FilterChain chain;

    private MockHttpServletRequest request;

    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {

        ProductionHttpsConfig config =
                new ProductionHttpsConfig();

        registration = config.productionHttpsFilter();

        filter = registration.getFilter();

        chain = mock(FilterChain.class);

        request = new MockHttpServletRequest();

        response = new MockHttpServletResponse();
    }

    @Test
    void shouldRegisterHttpsFilter() {

        assertNotNull(registration);

        assertNotNull(filter);
    }

    @Test
    void shouldRegisterFilterForAllUrlPatterns() {

        assertTrue(
                registration.getUrlPatterns()
                        .contains("/*")
        );
    }

    @Test
    void shouldRegisterFilterWithHighestPrecedence() {

        assertEquals(
                Ordered.HIGHEST_PRECEDENCE,
                registration.getOrder()
        );
    }

    @Test
    void shouldActivateHttpsFilterInProductionProfile() {

        MockEnvironment environment =
                new MockEnvironment();

        environment.setActiveProfiles("prod");

        try (var context =
                     new AnnotationConfigApplicationContext()) {

            context.setEnvironment(environment);

            context.register(
                    ProductionHttpsConfig.class
            );

            context.refresh();

            assertTrue(
                    context.containsBean(
                            "productionHttpsFilter"
                    )
            );
        }
    }

    @Test
    void shouldNotActivateHttpsFilterInLocalProfile() {

        MockEnvironment environment =
                new MockEnvironment();

        environment.setActiveProfiles("local");

        try (var context =
                     new AnnotationConfigApplicationContext()) {

            context.setEnvironment(environment);

            context.register(
                    ProductionHttpsConfig.class
            );

            context.refresh();

            assertFalse(
                    context.containsBean(
                            "productionHttpsFilter"
                    )
            );
        }
    }

    @Test
    void shouldNotActivateHttpsFilterInTestProfile() {

        MockEnvironment environment =
                new MockEnvironment();

        environment.setActiveProfiles("test");

        try (var context =
                     new AnnotationConfigApplicationContext()) {

            context.setEnvironment(environment);

            context.register(
                    ProductionHttpsConfig.class
            );

            context.refresh();

            assertFalse(
                    context.containsBean(
                            "productionHttpsFilter"
                    )
            );
        }
    }

    @Test
    void shouldNotActivateHttpsFilterWithoutProductionProfile() {

        MockEnvironment environment =
                new MockEnvironment();

        try (var context =
                     new AnnotationConfigApplicationContext()) {

            context.setEnvironment(environment);

            context.register(
                    ProductionHttpsConfig.class
            );

            context.refresh();

            assertFalse(
                    context.containsBean(
                            "productionHttpsFilter"
                    )
            );
        }
    }

    @Test
    void shouldRejectInsecureHttpRequest()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertHttpRequestRejected();
    }

    @Test
    void shouldRejectInsecureLoginRequest()
            throws Exception {

        configureHttpRequest(
                "POST",
                "/api/auth/login-password"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertHttpRequestRejected();
    }

    @Test
    void shouldRejectInsecureCorsPreflightRequest()
            throws Exception {

        configureHttpRequest(
                "OPTIONS",
                "/api/products"
        );

        request.addHeader(
                "Origin",
                "https://customer.example.com"
        );

        request.addHeader(
                "Access-Control-Request-Method",
                "GET"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertHttpRequestRejected();
    }

    @Test
    void shouldRejectAllInsecureHttpMethods()
            throws Exception {

        List<String> methods = List.of(
                "GET",
                "POST",
                "PUT",
                "PATCH",
                "DELETE",
                "OPTIONS",
                "HEAD"
        );

        for (String method : methods) {

            MockHttpServletRequest httpRequest =
                    new MockHttpServletRequest(
                            method,
                            "/api/products"
                    );

            httpRequest.setScheme("http");

            httpRequest.setSecure(false);

            MockHttpServletResponse httpResponse =
                    new MockHttpServletResponse();

            FilterChain httpChain =
                    mock(FilterChain.class);

            filter.doFilter(
                    httpRequest,
                    httpResponse,
                    httpChain
            );

            assertEquals(
                    403,
                    httpResponse.getStatus(),
                    "HTTP method must be rejected: "
                            + method
            );

            verifyNoInteractions(httpChain);
        }
    }

    @Test
    void shouldReturnJsonErrorForInsecureRequest()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(
                "application/json",
                response.getContentType()
        );

        assertEquals(
                "{\"message\":\"HTTPS is required\"}",
                response.getContentAsString()
        );
    }

    @Test
    void shouldDisableCachingForInsecureResponse()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(
                "no-store",
                response.getHeader("Cache-Control")
        );
    }

    @Test
    void shouldNotAddHstsToInsecureResponse()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertNull(
                response.getHeader(
                        "Strict-Transport-Security"
                )
        );
    }

    @Test
    void shouldNotRedirectInsecureHttpRequest()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(403, response.getStatus());

        assertNull(
                response.getHeader("Location")
        );
    }

    @Test
    void shouldRejectSpoofedForwardedProtoHeader()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        request.addHeader(
                "X-Forwarded-Proto",
                "https"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertHttpRequestRejected();
    }

    @Test
    void shouldRejectSpoofedForwardedHeader()
            throws Exception {

        configureHttpRequest(
                "GET",
                "/api/products"
        );

        request.addHeader(
                "Forwarded",
                "proto=https"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertHttpRequestRejected();
    }

    @Test
    void shouldAllowSecureHttpsRequestThroughFilter()
            throws Exception {

        configureHttpsRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        verify(chain, times(1))
                .doFilter(request, response);

        assertEquals(200, response.getStatus());
    }

    @Test
    void shouldAllowSecureLoginRequestThroughFilter()
            throws Exception {

        configureHttpsRequest(
                "POST",
                "/api/auth/login-password"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        verify(chain, times(1))
                .doFilter(request, response);
    }

    @Test
    void shouldAllowSecureCorsPreflightThroughFilter()
            throws Exception {

        configureHttpsRequest(
                "OPTIONS",
                "/api/products"
        );

        request.addHeader(
                "Origin",
                "https://customer.example.com"
        );

        request.addHeader(
                "Access-Control-Request-Method",
                "GET"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        verify(chain, times(1))
                .doFilter(request, response);
    }

    @Test
    void shouldAddHstsHeaderToSecureResponse()
            throws Exception {

        configureHttpsRequest(
                "GET",
                "/api/products"
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(
                "max-age=31536000",
                response.getHeader(
                        "Strict-Transport-Security"
                )
        );
    }

    @Test
    void shouldPreserveDownstreamUnauthorizedResponse()
            throws Exception {

        configureHttpsRequest(
                "GET",
                "/api/products"
        );

        doAnswer(invocation -> {

            response.setStatus(401);

            return null;

        }).when(chain).doFilter(
                request,
                response
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(401, response.getStatus());

        assertEquals(
                "max-age=31536000",
                response.getHeader(
                        "Strict-Transport-Security"
                )
        );
    }

    @Test
    void shouldPreserveDownstreamForbiddenResponse()
            throws Exception {

        configureHttpsRequest(
                "GET",
                "/api/products"
        );

        doAnswer(invocation -> {

            response.setStatus(403);

            return null;

        }).when(chain).doFilter(
                request,
                response
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(403, response.getStatus());

        assertEquals(
                "max-age=31536000",
                response.getHeader(
                        "Strict-Transport-Security"
                )
        );
    }

    @Test
    void shouldPreserveDownstreamServerErrorResponse()
            throws Exception {

        configureHttpsRequest(
                "GET",
                "/api/products"
        );

        doAnswer(invocation -> {

            response.setStatus(500);

            return null;

        }).when(chain).doFilter(
                request,
                response
        );

        filter.doFilter(
                request,
                response,
                chain
        );

        assertEquals(500, response.getStatus());

        assertEquals(
                "max-age=31536000",
                response.getHeader(
                        "Strict-Transport-Security"
                )
        );
    }

    private void configureHttpRequest(
            String method,
            String path
    ) {

        request.setMethod(method);

        request.setRequestURI(path);

        request.setScheme("http");

        request.setServerPort(8080);

        request.setSecure(false);
    }

    private void configureHttpsRequest(
            String method,
            String path
    ) {

        request.setMethod(method);

        request.setRequestURI(path);

        request.setScheme("https");

        request.setServerPort(443);

        request.setSecure(true);
    }

    private void assertHttpRequestRejected()
            throws Exception {

        assertEquals(403, response.getStatus());

        assertEquals(
                "application/json",
                response.getContentType()
        );

        assertEquals(
                "no-store",
                response.getHeader("Cache-Control")
        );

        assertEquals(
                "{\"message\":\"HTTPS is required\"}",
                response.getContentAsString()
        );

        verifyNoInteractions(chain);
    }
}
