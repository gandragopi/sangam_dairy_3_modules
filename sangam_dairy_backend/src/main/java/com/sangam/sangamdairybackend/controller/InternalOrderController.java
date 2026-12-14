package com.sangam.sangamdairybackend.controller;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.service.OrderService;

@RestController
@RequestMapping("/api/internal/orders")
public class InternalOrderController {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    public InternalOrderController(
            OrderRepository orderRepository,
            OrderService orderService) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
    }

    @GetMapping
    public ResponseEntity<List<Order>> getAllOrders() {
        return ResponseEntity.ok(orderRepository.findAll());
    }

    @GetMapping("/customer/{phone}")
    public ResponseEntity<List<OrderResponse>> getOrdersByCustomerPhone(
            @PathVariable String phone) {

        List<OrderResponse> responses = orderRepository.findByCustomerPhone(phone)
                .stream()
                .map(order -> orderService.getOrderDetails(order.getId()))
                .toList();

        return ResponseEntity.ok(responses);
    }
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getOrderDetails(id));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<Order> updateOrderStatus(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            @RequestParam(required = false) String status) {

        String newStatus = null;

        if (body != null && body.containsKey("status")) {
            newStatus = body.get("status");
        } else if (status != null && !status.trim().isEmpty()) {
            newStatus = status;
        }

        if (newStatus == null || newStatus.trim().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        Optional<Order> orderOptional = orderRepository.findById(id);

        if (orderOptional.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Order existingOrder = orderOptional.get();
        existingOrder.setStatus(newStatus.trim());

        return ResponseEntity.ok(orderRepository.save(existingOrder));
    }
}