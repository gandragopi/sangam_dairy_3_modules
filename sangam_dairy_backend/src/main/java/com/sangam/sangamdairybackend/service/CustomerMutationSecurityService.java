package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Customer;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerMutationSecurityService {

    private final CustomerOwnershipService ownershipService;

    private final CustomerAccountSecurityService accountSecurityService;

    public CustomerMutationSecurityService(
            CustomerOwnershipService ownershipService,
            CustomerAccountSecurityService accountSecurityService) {

        this.ownershipService = ownershipService;
        this.accountSecurityService = accountSecurityService;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String lockAuthenticatedCustomer(Jwt jwt) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        Customer customer =
                accountSecurityService.lockAccount(customerId);

        Object versionClaim =
                jwt.getClaims().get("tokenVersion");

        if (!Boolean.TRUE.equals(customer.getActive())
                || !(versionClaim instanceof Long
                     || versionClaim instanceof Integer)
                || ((Number) versionClaim).longValue()
                        != customer.getTokenVersion()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid customer account."
            );
        }

        return customerId;
    }
}