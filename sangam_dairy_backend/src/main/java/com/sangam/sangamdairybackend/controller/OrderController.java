package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.service.CustomerOrderService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final CustomerOrderService customerOrderService;

    public OrderController(
            CustomerOrderService customerOrderService) {

        this.customerOrderService = customerOrderService;
    }

    @GetMapping
    public ResponseEntity<List<Order>> getAllOrders(
            @AuthenticationPrincipal Jwt jwt) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(
                        customerOrderService.getOrders(jwt)
                );
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(
                        customerOrderService.getOrderDetails(
                                jwt,
                                id
                        )
                );
    }

    @GetMapping("/customer/{phone}")
    public ResponseEntity<List<Order>> getOrdersByCustomer(
            @PathVariable String phone,
            @AuthenticationPrincipal Jwt jwt) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(
                        customerOrderService.getOrdersByPhone(
                                jwt,
                                phone
                        )
                );
    }

    @PostMapping
    public ResponseEntity<Order> createOrder(
            @RequestBody OrderCreateRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Order savedOrder =
                customerOrderService.createOrder(
                        jwt,
                        request
                );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(savedOrder);
    }
}