package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.CartItem;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.entity.OrderItem;
import com.sangam.sangamdairybackend.repository.CartItemRepository;
import com.sangam.sangamdairybackend.repository.OrderItemRepository;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@CrossOrigin(origins = "*")
@SuppressWarnings("all")
public class OrderController {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartItemRepository cartItemRepository;

    public OrderController(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            CartItemRepository cartItemRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.cartItemRepository = cartItemRepository;
    }

    @GetMapping
    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Order> getOrderById(@PathVariable String id) {
        return orderRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/customer/{phone}")
    public List<Order> getOrdersByCustomerPhone(@PathVariable String phone) {
        return orderRepository.findByCustomerPhone(normalizePhone(phone));
    }

    @PostMapping
    public Order createOrder(@RequestBody Order order) {
        if (order.getId() == null || order.getId().trim().isEmpty()) {
            order.setId("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }
        if (order.getCreatedAt() == null) {
            order.setCreatedAt(LocalDateTime.now());
        }
        if (order.getStatus() == null || order.getStatus().trim().isEmpty()) {
            order.setStatus("PLACED");
        }
        if (order.getPaymentStatus() == null || order.getPaymentStatus().trim().isEmpty()) {
            order.setPaymentStatus("PENDING");
        }
        return orderRepository.save(order);
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<Order> updateOrderStatus(
            @PathVariable String id,
            @RequestBody(required = false) Map<String, String> body,
            @RequestParam(required = false) String status
    ) {
        String newStatus = null;
        if (body != null && body.containsKey("status")) {
            newStatus = body.get("status");
        } else if (status != null && !status.trim().isEmpty()) {
            newStatus = status;
        }

        final String statusToSet = newStatus;
        if (statusToSet == null) {
            return ResponseEntity.badRequest().build();
        }

        return orderRepository.findById(id)
                .map(existingOrder -> {
                    existingOrder.setStatus(statusToSet);
                    return ResponseEntity.ok(orderRepository.save(existingOrder));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<Order> updateOrder(@PathVariable String id, @RequestBody Order updatedOrder) {
        return orderRepository.findById(id)
                .map(existingOrder -> {
                    if (updatedOrder.getCustomerName() != null) existingOrder.setCustomerName(updatedOrder.getCustomerName());
                    if (updatedOrder.getCustomerPhone() != null) existingOrder.setCustomerPhone(updatedOrder.getCustomerPhone());
                    if (updatedOrder.getDeliveryAddress() != null) existingOrder.setDeliveryAddress(updatedOrder.getDeliveryAddress());
                    if (updatedOrder.getTotalAmount() != null) existingOrder.setTotalAmount(updatedOrder.getTotalAmount());
                    if (updatedOrder.getStatus() != null) existingOrder.setStatus(updatedOrder.getStatus());
                    if (updatedOrder.getPaymentStatus() != null) existingOrder.setPaymentStatus(updatedOrder.getPaymentStatus());
                    if (updatedOrder.getPaymentMethod() != null) existingOrder.setPaymentMethod(updatedOrder.getPaymentMethod());
                    if (updatedOrder.getTransactionId() != null) existingOrder.setTransactionId(updatedOrder.getTransactionId());
                    return ResponseEntity.ok(orderRepository.save(existingOrder));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    // ============================================================
    // PLACE AN ORDER FROM THE CUSTOMER'S CART
    // ============================================================

    // The app sends who is ordering and their cart key. Items and prices
    // come from the saved cart (never from the app), the order and its
    // items are saved together, and the cart is emptied.
    @Transactional
    @PostMapping("/checkout")
    public ResponseEntity<?> checkout(@RequestBody CheckoutRequest request) {
        if (request == null || isBlank(request.cartKey)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Cart key is required."));
        }

        String phone = normalizePhone(request.phone);
        if (phone.length() != 10) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "A valid 10-digit mobile number is required."));
        }

        List<CartItem> cartItems = cartItemRepository.findByCartKey(request.cartKey);
        if (cartItems.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Your cart is empty."));
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem cartItem : cartItems) {
            BigDecimal price = cartItem.getPrice() == null ? BigDecimal.ZERO : cartItem.getPrice();
            int quantity = cartItem.getQuantity() == null ? 1 : cartItem.getQuantity();
            subtotal = subtotal.add(price.multiply(BigDecimal.valueOf(quantity)));
        }

        double deliveryCharge = request.deliveryCharge == null
                ? 0
                : Math.max(0, Math.min(request.deliveryCharge, 500));

        Order order = new Order();
        order.setId("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        order.setCustomerName(request.customerName == null ? "" : request.customerName.trim());
        order.setCustomerPhone(phone);
        order.setDeliveryAddress(request.address == null ? "" : request.address.trim());
        order.setTotalAmount(subtotal.doubleValue() + deliveryCharge);
        order.setPaymentMethod(request.paymentMethod);
        order.setStatus("PLACED");
        order.setPaymentStatus("PENDING");
        order.setCreatedAt(LocalDateTime.now());
        Order savedOrder = orderRepository.save(order);

        for (CartItem cartItem : cartItems) {
            OrderItem item = new OrderItem();
            item.setOrderId(savedOrder.getId());
            item.setProductId(cartItem.getProductId());
            item.setProductName(cartItem.getProductName());
            item.setImage(cartItem.getImage());
            item.setPackSize(cartItem.getPackSize());
            item.setPrice(cartItem.getPrice() == null ? BigDecimal.ZERO : cartItem.getPrice());
            item.setQuantity(cartItem.getQuantity() == null ? 1 : cartItem.getQuantity());
            orderItemRepository.save(item);
        }

        cartItemRepository.deleteByCartKey(request.cartKey);

        return ResponseEntity.ok(savedOrder);
    }

    // ============================================================
    // ITEMS OF ONE ORDER
    // ============================================================

    @GetMapping("/{id}/items")
    public List<OrderItem> getOrderItems(@PathVariable String id) {
        return orderItemRepository.findByOrderId(id);
    }

    // ============================================================
    // HELPERS
    // ============================================================

    // Keep the last 10 digits, so "+91 98765 43210" and "9876543210" match.
    private static String normalizePhone(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static class CheckoutRequest {
        public String cartKey;
        public String customerName;
        public String phone;
        public String address;
        public String paymentMethod;
        public Double deliveryCharge;
    }
}
