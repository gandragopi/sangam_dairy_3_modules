
package com.sangam.sangamdairybackend.config;

import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class CustomerJwtSecurityConfig {

    @Value("${customer.service-jwt.secret}")
    private String secret;

    @Bean
    public JwtDecoder customerJwtDecoder() {

        byte[] bytes = Base64.getDecoder().decode(secret);

        if (bytes.length < 32) {
            throw new IllegalArgumentException(
                "Customer JWT secret must be at least 32 bytes"
            );
        }

        SecretKey key = new SecretKeySpec(bytes, "HmacSHA256");

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();

        OAuth2TokenValidator<Jwt> issuerValidator =
            JwtValidators.createDefaultWithIssuer("sangam-dairy-customer");

        OAuth2TokenValidator<Jwt> claimsValidator = jwt -> {

            String subject = jwt.getSubject();
            String customerId = jwt.getClaimAsString("customerId");
            String scope = jwt.getClaimAsString("scope");

            boolean valid = subject != null
                && !subject.isBlank()
                && subject.equals(customerId)
                && "customer".equals(scope)
                && jwt.getAudience().contains("sangam-dairy-customer-api")
                && jwt.getIssuedAt() != null
                && jwt.getExpiresAt() != null
                && !jwt.getExpiresAt().isAfter(
                    jwt.getIssuedAt().plusSeconds(3600)
                );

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
    @Order(3)
    public SecurityFilterChain customerApiSecurity(
        HttpSecurity http,
        @Qualifier("customerJwtDecoder") JwtDecoder decoder
    ) throws Exception {

        http
            .securityMatcher("/api/customer/**", "/api/customers/**")
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/customers").denyAll()
                .requestMatchers(HttpMethod.POST, "/api/customers").denyAll()
                .requestMatchers(HttpMethod.GET, "/api/customers/{id}").hasAuthority("SCOPE_customer")
                .requestMatchers("/api/customer/**").hasAuthority("SCOPE_customer")
                .anyRequest().denyAll()
            )
            .oauth2ResourceServer(oauth ->
                oauth.jwt(jwt -> jwt.decoder(decoder))
            );

        return http.build();
    }
}

