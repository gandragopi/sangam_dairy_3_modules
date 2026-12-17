package com.sangam.sangamdairybackend.config;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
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

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.time.Instant;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Configuration
public class CustomerJwtSecurityConfig {

    private static final String ISSUER =
            "sangam-dairy-customer";

    private static final String AUDIENCE =
            "sangam-dairy-customer-api";

    private static final long MAX_TOKEN_LIFETIME_SECONDS =
            3600;

    private static final long MAX_FUTURE_ISSUED_AT_SECONDS =
            30;

    @Value("${customer.service-jwt.secret}")
    private String secret;

    @Bean
    public JwtDecoder customerJwtDecoder(
            CustomerRepository customerRepository) {

        if (secret == null || secret.isBlank()) {

            throw new IllegalStateException(
                    "Customer JWT secret is required.");
        }

        byte[] bytes;

        try {

            bytes = Base64.getDecoder().decode(secret);

        } catch (IllegalArgumentException exception) {

            throw new IllegalStateException(
                    "Customer JWT secret must be valid Base64.");
        }

        if (bytes.length < 32) {

            throw new IllegalStateException(
                    "Customer JWT secret must contain at least 32 bytes.");
        }

        SecretKey key = new SecretKeySpec(
                bytes,
                "HmacSHA256"
        );

        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withSecretKey(key)
                        .macAlgorithm(MacAlgorithm.HS256)
                        .build();

        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(
                        ISSUER
                );

        OAuth2TokenValidator<Jwt> claimsValidator =
                this::validateClaims;

        OAuth2TokenValidator<Jwt> standardValidator =
                new DelegatingOAuth2TokenValidator<>(
                        issuerValidator,
                        claimsValidator
                );

        decoder.setJwtValidator(jwt -> {

            OAuth2TokenValidatorResult standardResult =
                    standardValidator.validate(jwt);

            if (standardResult.hasErrors()) {

                return standardResult;
            }

            return validateAccount(
                    jwt,
                    customerRepository
            );
        });

        return decoder;
    }

    private OAuth2TokenValidatorResult validateClaims(
            Jwt jwt) {

        String subject = jwt.getSubject();

        Object customerId =
                jwt.getClaims().get("customerId");

        Object scope =
                jwt.getClaims().get("scope");

        Instant issuedAt = jwt.getIssuedAt();

        Instant expiresAt = jwt.getExpiresAt();

        Instant now = Instant.now();

        if (subject == null
                || subject.isBlank()
                || subject.length() > 255
                || !subject.equals(customerId)
                || !"customer".equals(scope)
                || !List.of(AUDIENCE).equals(
                        jwt.getAudience()
                )
                || issuedAt == null
                || expiresAt == null
                || !expiresAt.isAfter(issuedAt)
                || !expiresAt.isAfter(now)
                || issuedAt.isAfter(
                        now.plusSeconds(
                                MAX_FUTURE_ISSUED_AT_SECONDS
                        )
                )
                || Duration.between(
                        issuedAt,
                        expiresAt
                ).compareTo(
                        Duration.ofSeconds(
                                MAX_TOKEN_LIFETIME_SECONDS
                        )
                ) > 0
                || readTokenVersion(jwt) == null
                || !validJwtId(jwt.getId())) {

            return invalidToken();
        }

        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult validateAccount(
            Jwt jwt,
            CustomerRepository customerRepository) {

        Long tokenVersion = readTokenVersion(jwt);

        if (tokenVersion == null) {

            return invalidToken();
        }

        Customer customer;

        try {

            customer = customerRepository
                    .findById(jwt.getSubject())
                    .orElse(null);

        } catch (DataAccessException exception) {

            // Fail closed when account state cannot be checked.
            return invalidToken();
        }

        if (customer == null
                || !Boolean.TRUE.equals(
                        customer.getActive()
                )
                || customer.getTokenVersion()
                        != tokenVersion.longValue()) {

            return invalidToken();
        }

        boolean verifiedMobile =
                customer.isMobileVerified()
                && customer.getMobileVerifiedAt() != null
                && customer.getPhone() != null
                && !customer.getPhone().isBlank();

        boolean verifiedEmail =
                customer.isEmailVerified()
                && customer.getEmailVerifiedAt() != null
                && customer.getEmail() != null
                && !customer.getEmail().isBlank();

        if (!verifiedMobile && !verifiedEmail) {

            return invalidToken();
        }

        Object tokenPhone =
                jwt.getClaims().get("phone");

        if (verifiedMobile) {

            if (!Objects.equals(
                    customer.getPhone(),
                    tokenPhone
            )) {

                return invalidToken();
            }

        } else if (tokenPhone != null) {

            return invalidToken();
        }

        return OAuth2TokenValidatorResult.success();
    }

    private static Long readTokenVersion(Jwt jwt) {

        Object value =
                jwt.getClaims().get("tokenVersion");

        long version;

        if (value instanceof Long number) {

            version = number;

        } else if (value instanceof Integer number) {

            version = number.longValue();

        } else {

            return null;
        }

        return version >= 0 ? version : null;
    }

    private static boolean validJwtId(String value) {

        if (value == null || value.length() != 36) {

            return false;
        }

        try {

            return UUID.fromString(value)
                    .toString()
                    .equals(value);

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }

    private static OAuth2TokenValidatorResult
    invalidToken() {

        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token")
        );
    }

    @Bean
    @Order(3)
    public SecurityFilterChain customerApiSecurity(
            HttpSecurity http,
            @Qualifier("customerJwtDecoder")
            JwtDecoder decoder) throws Exception {

        http
                .securityMatcher(
                        "/api/customer/**",
                        "/api/customers/**",
                        "/api/addresses",
                        "/api/addresses/**",
                        "/api/cart",
                        "/api/cart/**",
                        "/api/orders",
                        "/api/orders/**",
                        "/api/payments",
                        "/api/payments/**",
                        "/api/wallet",
                        "/api/wallet/**",
                        "/api/subscriptions",
                        "/api/subscriptions/**",
                        "/api/referrals",
                        "/api/referrals/**",
                        "/api/referral",
                        "/api/referral/**",
                        "/api/notifications",
                        "/api/notifications/**",
                        "/api/support",
                        "/api/support/**",
                        "/api/deliveries",
                        "/api/deliveries/**"
                )
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/customers"
                        ).denyAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/customers"
                        ).denyAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/customers/{id}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/addresses"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/addresses"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/addresses/{id}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/cart/{cartKey}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/cart"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/cart/{id}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/cart/{id}",
                                "/api/cart/clear/{cartKey}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/orders",
                                "/api/orders/{id}",
                                "/api/orders/customer/{phone}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/orders"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/payments/{paymentReference}",
                                "/api/payments/order/{orderKey}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                "/api/payments",
                                "/api/payments/**"
                        ).denyAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/wallet",
                                "/api/wallet/{customerKey}",
                                "/api/subscriptions",
                                "/api/subscriptions/{customerKey}",
                                "/api/referrals",
                                "/api/referrals/{referrerKey}",
                                "/api/referral",
                                "/api/referral/{referrerKey}",
                                "/api/notifications",
                                "/api/notifications/{customerKey}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/subscriptions"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/subscriptions/{id}/status",
                                "/api/notifications/{id}/read"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/subscriptions/{id}",
                                "/api/notifications/{id}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                "/api/wallet",
                                "/api/wallet/**",
                                "/api/subscriptions",
                                "/api/subscriptions/**",
                                "/api/referrals",
                                "/api/referrals/**",
                                "/api/referral",
                                "/api/referral/**",
                                "/api/notifications",
                                "/api/notifications/**"
                        ).denyAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/support/chat",
                                "/api/support/chat/{customerKey}",
                                "/api/support/tickets",
                                "/api/support/tickets/{id}",
                                "/api/support/tickets/{id}/messages",
                                "/api/deliveries",
                                "/api/deliveries/{customerKey}"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/support/chat",
                                "/api/support/tickets",
                                "/api/support/tickets/{id}/messages"
                        ).hasAuthority("SCOPE_customer")
                        .requestMatchers(
                                "/api/support",
                                "/api/support/**",
                                "/api/deliveries",
                                "/api/deliveries/**"
                        ).denyAll()

                        .anyRequest().denyAll()
                )
                .oauth2ResourceServer(oauth ->
                        oauth.jwt(jwt ->
                                jwt.decoder(decoder)
                        )
                );

        return http.build();
    }
}
