package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Address;
import com.sangam.sangamdairybackend.repository.AddressRepository;
import com.sangam.sangamdairybackend.service.CustomerOwnershipService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/addresses")
public class ProfileController {

    private final AddressRepository addressRepository;

    private final CustomerOwnershipService ownershipService;

    public ProfileController(
            AddressRepository addressRepository,
            CustomerOwnershipService ownershipService) {

        this.addressRepository = addressRepository;
        this.ownershipService = ownershipService;
    }

    @GetMapping
    public ResponseEntity<List<Address>> getAddresses(
            @RequestParam(required = false)
            String customerKey,
            @AuthenticationPrincipal Jwt jwt) {

        String authenticatedCustomerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        customerKey
                );

        List<Address> addresses =
                addressRepository.findByCustomerKey(
                        authenticatedCustomerId
                );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(addresses);
    }

    @PostMapping
    public ResponseEntity<Address> addAddress(
            @Valid @RequestBody AddressRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        String authenticatedCustomerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        request.customerKey()
                );

        Address address = new Address();

        address.setCustomerKey(authenticatedCustomerId);
        address.setFullName(request.fullName().trim());
        address.setPhone(request.phone().trim());
        address.setAddressLine(request.addressLine().trim());
        address.setCity(trimNullable(request.city()));
        address.setPincode(trimNullable(request.pincode()));
        address.setDefaultAddress(request.defaultAddress());

        Address savedAddress =
                addressRepository.save(address);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(savedAddress);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAddress(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        String authenticatedCustomerId =
                ownershipService.requireCustomerId(jwt);

        if (id == null || id <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid address ID."
            );
        }

        int deleted =
                addressRepository.deleteOwnedAddress(
                        id,
                        authenticatedCustomerId
                );

        if (deleted == 0) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Resource not found."
            );
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private static String trimNullable(String value) {

        return value == null ? null : value.trim();
    }

    public record AddressRequest(

            @Size(max = 255)
            String customerKey,

            @NotBlank
            @Size(max = 255)
            String fullName,

            @NotBlank
            @Size(max = 255)
            String phone,

            @NotBlank
            @Size(max = 500)
            String addressLine,

            @Size(max = 255)
            String city,

            @Size(max = 255)
            String pincode,

            boolean defaultAddress

    ) {

        @Override
        public String toString() {

            return "AddressRequest[REDACTED]";
        }
    }
}