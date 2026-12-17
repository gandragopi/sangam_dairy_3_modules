package com.sangam.sangamdairybackend.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class InternalServiceSecurityConfig {

    @Value("${INTERNAL_SERVICE_JWT_SECRET}")
    private String encodedSecret;

    @Bean
    public JwtDecoder internalServiceJwtDecoder() {

        byte[] secretBytes = Base64.getDecoder().decode(encodedSecret);

        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                "INTERNAL_SERVICE_JWT_SECRET must decode to at least 32 bytes"
            );
        }

        SecretKeySpec key = new SecretKeySpec(secretBytes, "HmacSHA256");

        NimbusJwtDecoder decoder = NimbusJwtDecoder
            .withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();

        OAuth2TokenValidator<Jwt> issuerValidator =
            JwtValidators.createDefaultWithIssuer("sangam-dairy-admin");

        OAuth2TokenValidator<Jwt> claimsValidator = jwt -> {

            Instant issuedAt = jwt.getIssuedAt();
            Instant expiresAt = jwt.getExpiresAt();
            Instant now = Instant.now();

            String scope = jwt.getClaimAsString("scope");

            boolean valid = "admin-backend".equals(jwt.getSubject())
                && jwt.getAudience().contains("sangam-dairy-customer")
                && scope != null
                && !scope.isBlank()
                && issuedAt != null
                && expiresAt != null
                && expiresAt.isAfter(issuedAt)
                && !issuedAt.isAfter(now.plusSeconds(30))
                && Duration.between(issuedAt, expiresAt).getSeconds() <= 300;

            return valid
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token")
                );
        };

        decoder.setJwtValidator(
            new DelegatingOAuth2TokenValidator<>(
                issuerValidator,
                claimsValidator
            )
        );

        return decoder;
    }

    @Bean
    @Order(2)
    public SecurityFilterChain internalServiceSecurity(
        HttpSecurity http,
        JwtDecoder internalServiceJwtDecoder
    ) throws Exception {

        http
            .securityMatcher(
                "/api/internal/customers/**",
                "/api/internal/products/**",
                "/api/internal/orders/**",
                "/api/internal/banners/**"
            )
            .cors(org.springframework.security.config.Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/internal/customers",
                    "/api/internal/customers/**"
                ).hasAuthority("SCOPE_customers:read")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/internal/products",
                    "/api/internal/products/**"
                ).hasAuthority("SCOPE_products:read")
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/internal/products",
                    "/api/internal/products/**"
                ).hasAuthority("SCOPE_products:write")
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/internal/products/**"
                ).hasAuthority("SCOPE_products:write")
                .requestMatchers(
                    HttpMethod.DELETE,
                    "/api/internal/products/**"
                ).hasAuthority("SCOPE_products:write")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/internal/orders",
                    "/api/internal/orders/**"
                ).hasAuthority("SCOPE_orders:read")
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/internal/orders/**"
                ).hasAuthority("SCOPE_orders:write")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/internal/banners",
                    "/api/internal/banners/**"
                ).hasAuthority("SCOPE_banners:read")
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/internal/banners",
                    "/api/internal/banners/**"
                ).hasAuthority("SCOPE_banners:write")
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/internal/banners/**"
                ).hasAuthority("SCOPE_banners:write")
                .requestMatchers(
                    HttpMethod.DELETE,
                    "/api/internal/banners/**"
                ).hasAuthority("SCOPE_banners:write")

                .anyRequest().denyAll()
            )
            .oauth2ResourceServer(oauth ->
                oauth.jwt(jwt -> jwt.decoder(internalServiceJwtDecoder))
            );

        return http.build();
    }
}
