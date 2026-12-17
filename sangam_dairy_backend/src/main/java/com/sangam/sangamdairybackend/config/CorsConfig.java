package com.sangam.sangamdairybackend.config;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class CorsConfig {

    private static final List<String> LOCAL_PATTERNS = List.of(
            "http://localhost:[*]",
            "http://127.0.0.1:[*]",
            "https://localhost:[*]",
            "https://127.0.0.1:[*]"
    );

    @Bean
    public UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origin-patterns:}")
            String allowedOrigins,
            Environment environment) {

        boolean production = environment.acceptsProfiles(
                Profiles.of("prod"));

        boolean local = environment.acceptsProfiles(
                Profiles.of("local & !prod"));

        List<String> origins = Arrays.stream(
                        allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .distinct()
                .toList();

        validateOrigins(origins, production, local);

        CorsConfiguration configuration =
                new CorsConfiguration();

        if (local) {
            configuration.setAllowedOriginPatterns(origins);
        } else {
            configuration.setAllowedOrigins(origins);
        }

        configuration.setAllowedMethods(List.of(
                "GET",
                "POST",
                "PUT",
                "PATCH",
                "DELETE",
                "OPTIONS"
        ));

        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept"
        ));

        configuration.setExposedHeaders(List.of("Retry-After"));

        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        // Internal APIs are intended for backend-to-backend
        // communication, not cross-origin browser requests.
        source.registerCorsConfiguration(
                "/api/internal/**",
                new CorsConfiguration()
        );

        source.registerCorsConfiguration(
                "/api/**",
                configuration
        );

        return source;
    }

    static void validateOrigins(
            List<String> origins,
            boolean production,
            boolean local) {

        if (production && origins.isEmpty()) {
            throw new IllegalStateException(
                    "Production CORS requires approved HTTPS origins");
        }

        for (String origin : origins) {

            if (local && LOCAL_PATTERNS.contains(origin)) {
                continue;
            }

            if (origin.contains("*")) {
                throw new IllegalStateException(
                        "Wildcard CORS origins are prohibited");
            }

            URI uri;

            try {
                uri = URI.create(origin);
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException(
                        "Invalid configured CORS origin");
            }

            String scheme = uri.getScheme();
            String host = uri.getHost();

            if (host == null
                    || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || (uri.getRawPath() != null
                        && !uri.getRawPath().isEmpty())
                    || uri.getPort() == 0
                    || uri.getPort() > 65535) {

                throw new IllegalStateException(
                        "CORS origins must contain only scheme, host and optional port");
            }

            String normalizedHost =
                    host.toLowerCase(Locale.ROOT);

            boolean loopback =
                    normalizedHost.equals("localhost")
                    || normalizedHost.endsWith(".localhost")
                    || normalizedHost.startsWith("127.")
                    || normalizedHost.equals("[::1]")
                    || normalizedHost.equals("::1")
                    || normalizedHost.equals("0.0.0.0");

            if (production && loopback) {
                throw new IllegalStateException(
                        "Localhost CORS origins are prohibited in production");
            }

            boolean https = "https".equals(scheme);

            boolean localHttp =
                    local
                    && loopback
                    && "http".equals(scheme);

            if (!https && !localHttp) {
                throw new IllegalStateException(
                        "CORS origins must use HTTPS outside local development");
            }
        }
    }
}