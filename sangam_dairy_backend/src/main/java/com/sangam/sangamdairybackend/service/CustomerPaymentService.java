package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.Payment;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.PaymentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CustomerPaymentService {

    private static final int MAX_REFERENCE_LENGTH = 255;

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final CustomerOwnershipService ownershipService;

    public CustomerPaymentService(
            PaymentRepository paymentRepository,
            OrderRepository orderRepository,
            CustomerOwnershipService ownershipService) {

        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.ownershipService = ownershipService;
    }

    @Transactional(readOnly = true)
    public Payment getPayment(
            Jwt jwt,
            String paymentReference) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        validateReference(paymentReference);

        return paymentRepository
                .findOwnedPaymentByReference(
                        paymentReference,
                        customerId
                )
                .orElseThrow(
                        CustomerPaymentService::resourceNotFound
                );
    }

    @Transactional(readOnly = true)
    public List<Payment> getPaymentsByOrderKey(
            Jwt jwt,
            String orderKey) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        validateReference(orderKey);

        orderRepository
                .findByOrderKeyAndCustomerId(
                        orderKey,
                        customerId
                )
                .orElseThrow(
                        CustomerPaymentService::resourceNotFound
                );

        return paymentRepository
                .findOwnedPaymentsByOrderKey(
                        orderKey,
                        customerId
                );
    }

    private static void validateReference(
            String reference) {

        if (reference == null
                || reference.isBlank()
                || reference.length() > MAX_REFERENCE_LENGTH
                || !reference.equals(reference.strip())
                || reference.codePoints()
                        .anyMatch(Character::isISOControl)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid request."
            );
        }
    }

    private static ResponseStatusException resourceNotFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Resource not found."
        );
    }
}