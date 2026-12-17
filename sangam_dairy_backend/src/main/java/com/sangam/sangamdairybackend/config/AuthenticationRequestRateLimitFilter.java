package com.sangam.sangamdairybackend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
@Order(Ordered.LOWEST_PRECEDENCE - 100)
public class AuthenticationRequestRateLimitFilter
        extends OncePerRequestFilter {

    private static final int MAX_REQUESTS = 60;

    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private static final long WINDOW_NANOS =
            TimeUnit.MINUTES.toNanos(1);

    private static final long CLEANUP_INTERVAL_NANOS =
            TimeUnit.SECONDS.toNanos(30);

    private final Map<String, RequestWindow> windows =
            new HashMap<>();

    private final java.util.function.LongSupplier nanoClock;

    private long lastCleanup;

    public AuthenticationRequestRateLimitFilter() {
        this(System::nanoTime);
    }

    AuthenticationRequestRateLimitFilter(
            java.util.function.LongSupplier nanoClock) {

        this.nanoClock = java.util.Objects.requireNonNull(nanoClock);
        this.lastCleanup = nanoClock.getAsLong();
    }

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request) {

        if (!"POST".equals(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI()
                .substring(request.getContextPath().length());

        return !switch (path) {
            case "/api/auth/send-otp",
                 "/api/auth/verify-otp",
                 "/api/auth/register",
                 "/api/auth/login-password",
                 "/api/auth/login-otp",
                 "/api/auth/forgot-password",
                 "/api/auth/reset-password" -> true;
            default -> false;
        };
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        // Never trust client-supplied forwarding headers.
        String clientAddress = request.getRemoteAddr();

        if (clientAddress == null || clientAddress.isBlank()) {
            clientAddress = "unknown";
        }

        long retryAfter = acquire(clientAddress);

        if (retryAfter > 0) {

            response.setStatus(429);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");

            response.setHeader(
                    "Retry-After",
                    Long.toString(retryAfter)
            );

            response.setHeader("Cache-Control", "no-store");

            response.getWriter().write(
                    "{\"success\":false,"
                    + "\"message\":\"Too many requests. "
                    + "Please try again later.\"}"
            );

            return;
        }

        filterChain.doFilter(request, response);
    }

    private synchronized long acquire(String clientAddress) {

        long now = nanoClock.getAsLong();

        if (now - lastCleanup >= CLEANUP_INTERVAL_NANOS) {

            removeExpiredWindows(now);

            lastCleanup = now;
        }

        RequestWindow window = windows.get(clientAddress);

        if (window != null
                && now - window.startedAt >= WINDOW_NANOS) {

            windows.remove(clientAddress);

            window = null;
        }

        if (window == null) {

            if (windows.size() >= MAX_TRACKED_CLIENTS) {

                removeExpiredWindows(now);

                if (windows.size() >= MAX_TRACKED_CLIENTS) {
                    return 60;
                }
            }

            windows.put(
                    clientAddress,
                    new RequestWindow(now)
            );

            return 0;
        }

        if (window.requests >= MAX_REQUESTS) {

            long remaining =
                    WINDOW_NANOS - (now - window.startedAt);

            return Math.max(
                    1,
                    (remaining + 999_999_999L)
                            / 1_000_000_000L
            );
        }

        window.requests++;

        return 0;
    }

    private void removeExpiredWindows(long now) {

        windows.entrySet().removeIf(entry ->
                now - entry.getValue().startedAt
                        >= WINDOW_NANOS
        );
    }

    private static final class RequestWindow {

        private final long startedAt;

        private int requests = 1;

        private RequestWindow(long startedAt) {
            this.startedAt = startedAt;
        }
    }
}
