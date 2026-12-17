package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.DeliverySchedule;
import com.sangam.sangamdairybackend.service.CustomerDeliveryService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/deliveries")
public class DeliveryController {

    private final CustomerDeliveryService deliveryService;

    public DeliveryController(
            CustomerDeliveryService deliveryService) {

        this.deliveryService = deliveryService;
    }

    @GetMapping
    public ResponseEntity<List<DeliverySchedule>> getDeliveries(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deliveryService.getDeliveries(
                        jwt,
                        customerKey
                ));
    }

    @GetMapping("/{customerKey}")
    public ResponseEntity<List<DeliverySchedule>> getDeliveriesByCustomer(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deliveryService.getDeliveries(
                        jwt,
                        customerKey
                ));
    }
}
