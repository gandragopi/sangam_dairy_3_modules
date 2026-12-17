package com.sangam.sangamdairybackend.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import com.sangam.sangamdairybackend.entity.Customer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.spec.SecretKeySpec;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class CustomerJwtService {

    private static final long TOKEN_VALIDITY_SECONDS = 3600;

    private final JwtEncoder jwtEncoder;

    public CustomerJwtService(
            @Value("${customer.service-jwt.secret}")
            String encodedSecret) {

        if (encodedSecret == null
                || encodedSecret.isBlank()) {

            throw new IllegalStateException(
                    "Customer JWT secret is required.");
        }

        byte[] secretBytes;

        try {

            secretBytes = Base64.getDecoder()
                    .decode(encodedSecret);

        } catch (IllegalArgumentException exception) {

            throw new IllegalStateException(
                    "Customer JWT secret must be valid Base64.");
        }

        if (secretBytes.length < 32) {

            throw new IllegalStateException(
                    "Customer JWT secret must contain at least 32 bytes.");
        }

        SecretKeySpec key = new SecretKeySpec(
                secretBytes,
                "HmacSHA256"
        );

        JWKSource<SecurityContext> source =
                new ImmutableSecret<>(key);

        this.jwtEncoder = new NimbusJwtEncoder(source);
    }

    public String generateToken(Customer customer) {

        if (customer == null
                || customer.getId() == null
                || customer.getId().isBlank()
                || !Boolean.TRUE.equals(customer.getActive())
                || customer.getTokenVersion() < 0) {

            throw new IllegalArgumentException(
                    "Invalid customer account.");
        }

        if ((!customer.isMobileVerified()
                || customer.getMobileVerifiedAt() == null)
                && (!customer.isEmailVerified()
                || customer.getEmailVerifiedAt() == null)) {

            throw new IllegalArgumentException(
                    "Customer contact verification is required.");
        }

        Instant now = Instant.now();

        JwtClaimsSet.Builder claims =
                JwtClaimsSet.builder()
                        .issuer("sangam-dairy-customer")
                        .subject(customer.getId())
                        .audience(
                                List.of(
                                        "sangam-dairy-customer-api"
                                )
                        )
                        .issuedAt(now)
                        .expiresAt(
                                now.plusSeconds(
                                        TOKEN_VALIDITY_SECONDS
                                )
                        )
                        .id(UUID.randomUUID().toString())
                        .claim(
                                "customerId",
                                customer.getId()
                        )
                        .claim(
                                "tokenVersion",
                                customer.getTokenVersion()
                        )
                        .claim("scope", "customer");

        if (customer.isMobileVerified()
                && customer.getMobileVerifiedAt() != null
                && customer.getPhone() != null
                && !customer.getPhone().isBlank()) {

            claims.claim(
                    "phone",
                    customer.getPhone()
            );
        }

        JwsHeader header =
                JwsHeader.with(MacAlgorithm.HS256)
                        .type("JWT")
                        .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(
                        header,
                        claims.build()
                )
        ).getTokenValue();
    }

    public long getTokenValiditySeconds() {

        return TOKEN_VALIDITY_SECONDS;
    }
}