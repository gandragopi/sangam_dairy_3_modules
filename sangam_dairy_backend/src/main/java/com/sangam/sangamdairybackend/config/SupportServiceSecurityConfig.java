package com.sangam.sangamdairybackend.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SupportServiceSecurityConfig {

    @Value("${support.service-jwt.secret}")
    private String encodedSecret;

    @Value("${support.service-jwt.issuer}")
    private String issuer;

    @Value("${support.service-jwt.audience}")
    private String audience;

    @Value("${support.service-jwt.subject}")
    private String subject;

    @Value("${support.service-jwt.scope}")
    private String scope;

    @Value("${support.service-jwt.max-lifetime-seconds:300}")
    private long maxLifetimeSeconds;

    @Bean
    public JwtDecoder supportJwtDecoder() {

        byte[] secretBytes;

        try {
            secretBytes = Base64.getDecoder().decode(encodedSecret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                "SUPPORT_SERVICE_JWT_SECRET must be valid Base64", ex
            );
        }

        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                "SUPPORT_SERVICE_JWT_SECRET must decode to at least 32 bytes"
            );
        }

        if (maxLifetimeSeconds <= 0 || maxLifetimeSeconds > 300) {
            throw new IllegalStateException(
                "Support JWT maximum lifetime must be between 1 and 300 seconds"
            );
        }

        SecretKeySpec key = new SecretKeySpec(secretBytes, "HmacSHA256");

        NimbusJwtDecoder decoder = NimbusJwtDecoder
            .withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();

        OAuth2TokenValidator<Jwt> issuerValidator =
            JwtValidators.createDefaultWithIssuer(issuer);

        OAuth2TokenValidator<Jwt> claimsValidator = jwt -> {

            boolean validAudience = jwt.getAudience().contains(audience);
            boolean validSubject = subject.equals(jwt.getSubject());
            boolean validScope = scope.equals(jwt.getClaimAsString("scope"));

            Instant issuedAt = jwt.getIssuedAt();
            Instant expiresAt = jwt.getExpiresAt();
            Instant now = Instant.now();

            boolean validTimes = issuedAt != null
                && expiresAt != null
                && expiresAt.isAfter(issuedAt)
                && !issuedAt.isAfter(now.plusSeconds(30))
                && Duration.between(issuedAt, expiresAt).getSeconds()
                    <= maxLifetimeSeconds;

            if (validAudience && validSubject && validScope && validTimes) {
                return OAuth2TokenValidatorResult.success();
            }

            return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(
                    "invalid_token",
                    "Invalid support service JWT claims",
                    null
                )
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
    @Order(1)
    public SecurityFilterChain internalSupportSecurity(
        HttpSecurity http
    ) throws Exception {

        http
            .securityMatcher("/api/internal/support/**")
            .cors(org.springframework.security.config.Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth ->
                auth.anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.decoder(supportJwtDecoder())));

        return http.build();
    }

    @Bean
    @Order(4)
    public SecurityFilterChain existingApiSecurity(
        HttpSecurity http
    ) throws Exception {

        http
            .cors(org.springframework.security.config.Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .authorizeHttpRequests(auth -> auth
    .requestMatchers(
        org.springframework.http.HttpMethod.POST,
        "/api/auth/send-otp",
        "/api/auth/verify-otp",
        "/api/auth/register",
        "/api/auth/login-password",
        "/api/auth/login-otp",
        "/api/auth/forgot-password",
        "/api/auth/reset-password"
    ).permitAll()
    .requestMatchers(
        "/api/products/admin",
        "/api/products/admin/**"
    ).denyAll()
    .requestMatchers(
        org.springframework.http.HttpMethod.GET,
        "/api/health",
        "/api/products",
        "/api/products/",
        "/api/products/all",
        "/api/products/active",
        "/api/products/{id}",
        "/api/products/category/{category}",
        "/api/banners",
        "/api/banners/{id}",
        "/api/offers",
        "/api/offers/verify/{code}"
    ).permitAll()
    .anyRequest().denyAll()
);
        return http.build();
    }
}
