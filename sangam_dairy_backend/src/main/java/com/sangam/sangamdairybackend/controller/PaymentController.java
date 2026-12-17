package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Payment;
import com.sangam.sangamdairybackend.service.CustomerPaymentService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final CustomerPaymentService paymentService;

    public PaymentController(
            CustomerPaymentService paymentService) {

        this.paymentService = paymentService;
    }

    @GetMapping("/{paymentReference}")
    public ResponseEntity<Payment> getPayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String paymentReference) {

        Payment payment = paymentService.getPayment(
                jwt,
                paymentReference
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(payment);
    }

    @GetMapping("/order/{orderKey}")
    public ResponseEntity<List<Payment>> getPaymentsByOrderKey(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String orderKey) {

        List<Payment> payments =
                paymentService.getPaymentsByOrderKey(
                        jwt,
                        orderKey
                );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(payments);
    }
}