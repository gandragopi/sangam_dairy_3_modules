package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.service.CustomerOwnershipService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerRepository customerRepository;

    private final CustomerOwnershipService ownershipService;

    public CustomerController(
            CustomerRepository customerRepository,
            CustomerOwnershipService ownershipService) {

        this.customerRepository = customerRepository;
        this.ownershipService = ownershipService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Customer> getCustomerById(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {

        ownershipService.requireResourceOwnership(
                jwt,
                id
        );

        return customerRepository.findById(id)
                .map(customer ->
                        ResponseEntity.ok()
                                .cacheControl(
                                        CacheControl.noStore()
                                )
                                .body(customer)
                )
                .orElseGet(() ->
                        ResponseEntity.notFound()
                                .cacheControl(
                                        CacheControl.noStore()
                                )
                                .build()
                );
    }
}