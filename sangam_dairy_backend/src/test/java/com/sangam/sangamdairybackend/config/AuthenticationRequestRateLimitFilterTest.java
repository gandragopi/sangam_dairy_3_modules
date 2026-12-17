package com.sangam.sangamdairybackend.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import static org.junit.jupiter.api.Assertions.*;

class AuthenticationRequestRateLimitFilterTest {

    private AuthenticationRequestRateLimitFilter filter;

    @BeforeEach
    void setUp() {

        filter = new AuthenticationRequestRateLimitFilter();
    }

    private MockHttpServletResponse request(
            String method,
            String path,
            String address,
            String forwardedAddress) throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest(method, path);

        request.setRemoteAddr(address);

        if (forwardedAddress != null) {

            request.addHeader(
                    "X-Forwarded-For",
                    forwardedAddress
            );
        }

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                new MockFilterChain()
        );

        return response;
    }

    private void exhaustLimit(String address)
            throws Exception {

        for (int i = 0; i < 60; i++) {

            assertEquals(
                    200,
                    request(
                            "POST",
                            "/api/auth/login-password",
                            address,
                            null
                    ).getStatus()
            );
        }
    }

    @Test
    void rejectsRequestsAfterLimit() throws Exception {

        exhaustLimit("192.0.2.1");

        var response = request(
                "POST",
                "/api/auth/login-password",
                "192.0.2.1",
                null
        );

        assertEquals(429, response.getStatus());

        assertEquals(
                "no-store",
                response.getHeader("Cache-Control")
        );

        long retryAfter = Long.parseLong(
                response.getHeader("Retry-After")
        );

        assertTrue(retryAfter >= 1 && retryAfter <= 60);

        assertEquals(
                "{\"success\":false,\"message\":"
                + "\"Too many requests. "
                + "Please try again later.\"}",
                response.getContentAsString()
        );
    }

    @Test
    void differentClientsHaveIndependentLimits()
            throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                200,
                request(
                        "POST",
                        "/api/auth/login-password",
                        "192.0.2.2",
                        null
                ).getStatus()
        );
    }

    @Test
    void forwardedHeadersCannotBypassLimit()
            throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                429,
                request(
                        "POST",
                        "/api/auth/login-password",
                        "192.0.2.1",
                        "192.0.2.99"
                ).getStatus()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/auth/send-otp",
            "/api/auth/verify-otp",
            "/api/auth/register",
            "/api/auth/login-password",
            "/api/auth/login-otp",
            "/api/auth/forgot-password",
            "/api/auth/reset-password"
    })
    void authenticationEndpointsShareLimit(String path)
            throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                429,
                request(
                        "POST",
                        path,
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/internal/products",
            "/api/internal/support/tickets/1/messages",
            "/api/orders",
            "/api/cart",
            "/api/support/chat"
    })
    void unrelatedPostEndpointsAreNotThrottled(String path)
            throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                200,
                request(
                        "POST",
                        path,
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }

    @Test
    void publicReadsAreNotThrottled() throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                200,
                request(
                        "GET",
                        "/api/products",
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }

    @Test
    void corsPreflightIsNotThrottled() throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                200,
                request(
                        "OPTIONS",
                        "/api/auth/login-password",
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }

    @Test
    void expiredWindowAllowsNewRequests() throws Exception {

        var clock = new java.util.concurrent.atomic.AtomicLong();

        filter = new AuthenticationRequestRateLimitFilter(
                clock::get
        );

        exhaustLimit("192.0.2.1");

        clock.set(
                java.util.concurrent.TimeUnit.SECONDS.toNanos(59)
        );

        var blocked = request(
                "POST",
                "/api/auth/login-password",
                "192.0.2.1",
                null
        );

        assertEquals(429, blocked.getStatus());
        assertEquals("1", blocked.getHeader("Retry-After"));

        clock.set(
                java.util.concurrent.TimeUnit.MINUTES.toNanos(1)
        );

        assertEquals(
                200,
                request(
                        "POST",
                        "/api/auth/login-password",
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }

    @Test
    void concurrentRequestsCannotExceedLimit() throws Exception {

        filter = new AuthenticationRequestRateLimitFilter(
                () -> 0L
        );

        try (var executor =
                java.util.concurrent.Executors.newFixedThreadPool(12)) {

            var tasks = new java.util.ArrayList<
                    java.util.concurrent.Callable<Integer>>();

            for (int i = 0; i < 100; i++) {

                tasks.add(() -> request(
                        "POST",
                        "/api/auth/login-password",
                        "192.0.2.1",
                        null
                ).getStatus());
            }

            int accepted = 0;
            int rejected = 0;

            for (var result : executor.invokeAll(tasks)) {

                int status = result.get();

                if (status == 200) {
                    accepted++;
                } else {
                    assertEquals(429, status);
                    rejected++;
                }
            }

            assertEquals(60, accepted);
            assertEquals(40, rejected);
        }
    }

    @Test
    void capacityIsBoundedAndExpiredEntriesAreReclaimed()
            throws Exception {

        var clock = new java.util.concurrent.atomic.AtomicLong();

        filter = new AuthenticationRequestRateLimitFilter(
                clock::get
        );

        for (int i = 1; i <= 10_000; i++) {

            assertEquals(
                    200,
                    request(
                            "POST",
                            "/api/auth/login-password",
                            "2001:db8::" + Integer.toHexString(i),
                            null
                    ).getStatus()
            );
        }

        assertEquals(
                429,
                request(
                        "POST",
                        "/api/auth/login-password",
                        "192.0.2.1",
                        null
                ).getStatus()
        );

        clock.set(
                java.util.concurrent.TimeUnit.MINUTES.toNanos(1)
        );

        assertEquals(
                200,
                request(
                        "POST",
                        "/api/auth/login-password",
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }

    @Test
    void unknownAuthenticationRouteIsNotThrottled()
            throws Exception {

        exhaustLimit("192.0.2.1");

        assertEquals(
                200,
                request(
                        "POST",
                        "/api/auth/unknown",
                        "192.0.2.1",
                        null
                ).getStatus()
        );
    }
}
