package com.sangam.sangamdairybackend.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CustomerOwnershipService {

    private static final String CUSTOMER_ISSUER =
            "sangam-dairy-customer";

    private static final String CUSTOMER_AUDIENCE =
            "sangam-dairy-customer-api";

    public String requireCustomerId(Jwt jwt) {

        if (jwt == null) {
            throw unauthorized();
        }

        String customerId = jwt.getSubject();

        Object customerIdClaim =
                jwt.getClaims().get("customerId");

        Object scope =
                jwt.getClaims().get("scope");

        if (customerId == null
                || customerId.isBlank()
                || customerId.length() > 255
                || !customerId.equals(customerIdClaim)
                || !"customer".equals(scope)
                || !CUSTOMER_ISSUER.equals(
                        jwt.getClaims().get("iss")
                )
                || !List.of(CUSTOMER_AUDIENCE).equals(
                        jwt.getClaims().get("aud")
                )) {

            throw unauthorized();
        }

        return customerId;
    }

    public String resolveCustomerKey(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId = requireCustomerId(jwt);

        if (requestedCustomerKey == null) {
            return customerId;
        }

        if (!customerId.equals(requestedCustomerKey)) {
            throw forbidden();
        }

        return customerId;
    }

    public void requireResourceOwnership(
            Jwt jwt,
            String resourceCustomerId) {

        String customerId = requireCustomerId(jwt);

        if (resourceCustomerId == null
                || !customerId.equals(resourceCustomerId)) {

            throw resourceNotFound();
        }
    }

    public String requireVerifiedMobile(Jwt jwt) {

        requireCustomerId(jwt);

        Object phoneClaim =
                jwt.getClaims().get("phone");

        if (!(phoneClaim instanceof String phone)
                || phone.isBlank()) {

            throw forbidden();
        }

        return phone;
    }

    private static ResponseStatusException unauthorized() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Customer authentication required."
        );
    }

    private static ResponseStatusException forbidden() {

        return new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Access denied."
        );
    }

    private static ResponseStatusException resourceNotFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Resource not found."
        );
    }
}