package com.sangam.sangamdairybackend.controller;


import java.util.Optional;import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.service.OrderService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
@CrossOrigin(origins = "*")
public class OrderController {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    public OrderController(
            OrderRepository orderRepository,
            OrderService orderService) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
    }

    // GET ALL ORDERS
    @GetMapping
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    // GET ORDER DETAILS WITH ITEMS
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOrderById(
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getOrderDetails(id));
    }

    // GET ORDERS BY CUSTOMER PHONE
    @GetMapping("/customer/{phone}")
    public List<Order> getOrdersByCustomerPhone(
            @PathVariable String phone) {
        return orderRepository.findByCustomerPhone(phone);
    }

    // CREATE ORDER WITH MULTIPLE ITEMS
    @PostMapping
    public ResponseEntity<Order> createOrder(
            @RequestBody OrderCreateRequest request) {
        Order savedOrder = orderService.createOrder(request);
        return ResponseEntity.ok(savedOrder);
    }

    // UPDATE ORDER STATUS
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
        existingOrder.setStatus(newStatus);

        return ResponseEntity.ok(orderRepository.save(existingOrder));
    }

    // UPDATE ORDER
    @PutMapping("/{id}")
    public ResponseEntity<Order> updateOrder(
            @PathVariable Long id,
            @RequestBody Order updatedOrder) {

        return orderRepository.findById(id)
                .map(existingOrder -> {

                    if (updatedOrder.getCustomerName() != null) {
                        existingOrder.setCustomerName(
                                updatedOrder.getCustomerName());
                    }

                    if (updatedOrder.getCustomerPhone() != null) {
                        existingOrder.setCustomerPhone(
                                updatedOrder.getCustomerPhone());
                    }

                    if (updatedOrder.getDeliveryAddress() != null) {
                        existingOrder.setDeliveryAddress(
                                updatedOrder.getDeliveryAddress());
                    }

                    if (updatedOrder.getTotalAmount() != null) {
                        existingOrder.setTotalAmount(
                                updatedOrder.getTotalAmount());
                    }

                    if (updatedOrder.getStatus() != null) {
                        existingOrder.setStatus(updatedOrder.getStatus());
                    }

                    if (updatedOrder.getPaymentStatus() != null) {
                        existingOrder.setPaymentStatus(
                                updatedOrder.getPaymentStatus());
                    }

                    if (updatedOrder.getPaymentMethod() != null) {
                        existingOrder.setPaymentMethod(
                                updatedOrder.getPaymentMethod());
                    }

                    if (updatedOrder.getTransactionId() != null) {
                        existingOrder.setTransactionId(
                                updatedOrder.getTransactionId());
                    }

                    return ResponseEntity.ok(
                            orderRepository.save(existingOrder));
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
