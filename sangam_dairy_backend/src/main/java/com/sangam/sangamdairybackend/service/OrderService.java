package com.sangam.sangamdairybackend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.entity.OrderItem;
import com.sangam.sangamdairybackend.entity.Payment;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.OrderItemRepository;
import com.sangam.sangamdairybackend.repository.PaymentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final PaymentRepository paymentRepository;

    public OrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            PaymentRepository paymentRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.paymentRepository = paymentRepository;
    }

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final BigDecimal DELIVERY_FEE = new BigDecimal("40.00");
    private static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("500.00");

    @Transactional
    public Order createOrder(OrderCreateRequest request) {

        if (request == null) {
            throw new IllegalArgumentException("Order request is required");
        }

        if (request.getCustomerName() == null || request.getCustomerName().trim().isEmpty()) {
            throw new IllegalArgumentException("Customer name is required");
        }

        List<OrderCreateRequest.OrderItemRequest> items =
                request.getItems() == null ? new ArrayList<>() : request.getItems();

        if (items.isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item");
        }

        List<Product> products = new ArrayList<>();
        List<BigDecimal> verifiedPrices = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (OrderCreateRequest.OrderItemRequest item : items) {
            if (item == null ||
                    item.getProductId() == null || item.getProductId() <= 0 ||
                    item.getProductName() == null || item.getProductName().trim().isEmpty() ||
                    item.getPrice() == null || item.getPrice().signum() <= 0 ||
                    item.getQuantity() == null || item.getQuantity() <= 0 ||
                    item.getPackSize() == null || item.getPackSize().trim().isEmpty()) {
                throw new IllegalArgumentException("Invalid order item details");
            }

            Product product = productRepository.findById(item.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Product not found: " + item.getProductId()));

            if (!product.isActive()) {
                throw new IllegalArgumentException("Product is inactive: " + item.getProductId());
            }

            BigDecimal actualPrice = resolveProductPrice(product, item.getPackSize());

            if (item.getPrice().compareTo(actualPrice) != 0) {
                throw new IllegalArgumentException(
                        "Product price mismatch: " + product.getName());
            }

            products.add(product);
            verifiedPrices.add(actualPrice);
            subtotal = subtotal.add(actualPrice.multiply(BigDecimal.valueOf(item.getQuantity())));
        }

        BigDecimal deliveryFee = subtotal.compareTo(FREE_DELIVERY_THRESHOLD) >= 0
                ? BigDecimal.ZERO : DELIVERY_FEE;

        BigDecimal calculatedTotal = subtotal.add(deliveryFee)
                .setScale(2, RoundingMode.HALF_UP);

        if (request.getTotalAmount() == null ||
                BigDecimal.valueOf(request.getTotalAmount())
                        .setScale(2, RoundingMode.HALF_UP)
                        .compareTo(calculatedTotal) != 0) {
            throw new IllegalArgumentException(
                    "Order total mismatch. Expected total: " + calculatedTotal);
        }

        Order order = new Order();
        order.setCustomerName(request.getCustomerName());
        order.setCustomerPhone(request.getPhone());
        order.setDeliveryAddress(request.getAddress());
        order.setTotalAmount(calculatedTotal.doubleValue());
        order.setPaymentMethod(request.getPaymentMethod());
        order.setPaymentStatus(request.getPaymentStatus() == null
                ? "PENDING" : request.getPaymentStatus());
        order.setTransactionId(request.getTransactionId());
        String requestedOrderKey = request.getOrderKey();
        if (requestedOrderKey == null ||
                requestedOrderKey.trim().isEmpty() ||
                "guest_cart".equalsIgnoreCase(requestedOrderKey.trim())) {
            requestedOrderKey = "ORD-" + UUID.randomUUID().toString();
        }
        order.setOrderKey(requestedOrderKey);
        order.setStatus("PLACED");
        order.setCreatedAt(LocalDateTime.now());
        order.setOrderDate(LocalDateTime.now());

        Order savedOrder = orderRepository.save(order);
        List<OrderItem> orderItems = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            OrderCreateRequest.OrderItemRequest itemRequest = items.get(i);
            Product product = products.get(i);

            OrderItem item = new OrderItem();
            item.setOrderId(savedOrder.getId());
            item.setProductId(itemRequest.getProductId());
            item.setProductName(product.getName());
            item.setQuantity(itemRequest.getQuantity());
            item.setPrice(verifiedPrices.get(i));
            item.setImage(itemRequest.getImage());
            item.setPackSize(itemRequest.getPackSize());
            orderItems.add(item);
        }

        orderItemRepository.saveAll(orderItems);

        if (savedOrder.getPaymentMethod() != null &&
                "Cash on Delivery".equalsIgnoreCase(
                        savedOrder.getPaymentMethod().trim())) {

            Payment payment = new Payment();
            LocalDateTime paymentTime = LocalDateTime.now();

            payment.setOrderKey(savedOrder.getOrderKey());
            payment.setPaymentReference(
                    "PAY-" + savedOrder.getId() + "-" +
                    UUID.randomUUID().toString()
            );
            payment.setAmount(calculatedTotal);
            payment.setPaymentMethod(savedOrder.getPaymentMethod());
            payment.setStatus(savedOrder.getPaymentStatus());
            payment.setTransactionId(savedOrder.getTransactionId());
            payment.setCreatedAt(paymentTime);
            payment.setUpdatedAt(paymentTime);

            paymentRepository.save(payment);
        }

        return savedOrder;
    }

    private BigDecimal resolveProductPrice(Product product, String requestedPackSize) {
        String requested = normalizePackSize(requestedPackSize);

        if (product.getVariants() != null && !product.getVariants().trim().isEmpty()) {
            try {
                JsonNode variants = OBJECT_MAPPER.readTree(product.getVariants());

                if (variants.isArray()) {
                    for (JsonNode variant : variants) {
                        JsonNode packNode = variant.hasNonNull("packSize")
                                ? variant.get("packSize") : variant.get("label");

                        if (packNode != null &&
                                normalizePackSize(packNode.asText()).equals(requested)) {
                            JsonNode priceNode = variant.get("price");

                            if (priceNode == null || !priceNode.isNumber()) {
                                throw new IllegalArgumentException("Invalid product variant price");
                            }

                            BigDecimal price = priceNode.decimalValue();
                            if (price.signum() <= 0) {
                                throw new IllegalArgumentException("Invalid product variant price");
                            }
                            return price.setScale(2, RoundingMode.HALF_UP);
                        }
                    }
                }
            } catch (IllegalArgumentException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new IllegalArgumentException("Product variant data is invalid");
            }

            throw new IllegalArgumentException(
                    "Invalid pack size for product: " + product.getName());
        }

        if (product.getPackSize() == null ||
                !normalizePackSize(product.getPackSize()).equals(requested) ||
                product.getPrice() == null || product.getPrice() <= 0) {
            throw new IllegalArgumentException(
                    "Invalid pack size or price for product: " + product.getName());
        }

        return BigDecimal.valueOf(product.getPrice())
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizePackSize(String packSize) {
        return packSize == null ? "" : packSize.replaceAll("\\s+", "").toUpperCase();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderDetails(Long orderId) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Order not found: " + orderId));

        List<OrderItem> savedItems =
                orderItemRepository.findByOrderId(orderId);

        OrderResponse response = new OrderResponse();

        response.setId(order.getId());
        response.setCustomerName(order.getCustomerName());
        response.setCustomerPhone(order.getCustomerPhone());
        response.setDeliveryAddress(order.getDeliveryAddress());
        response.setTotalAmount(order.getTotalAmount());
        response.setStatus(order.getStatus());
        response.setPaymentStatus(order.getPaymentStatus());
        response.setPaymentMethod(order.getPaymentMethod());
        response.setTransactionId(order.getTransactionId());
        response.setCreatedAt(order.getCreatedAt());

        response.setOrderKey(order.getOrderKey());

        BigDecimal subtotal = savedItems.stream()
                .map(item -> item.getPrice().multiply(
                        BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal total = BigDecimal.valueOf(order.getTotalAmount());
        response.setSubtotal(subtotal);
        response.setDeliveryCharges(total.subtract(subtotal));

        paymentRepository.findByOrderKey(order.getOrderKey())
                .stream()
                .max(Comparator
                        .comparing(Payment::getUpdatedAt,
                                Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Payment::getCreatedAt,
                                Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(Payment::getPaymentReference)
                .ifPresent(response::setPaymentReference);


        List<OrderResponse.OrderItemResponse> responseItems =
                new ArrayList<>();

        for (OrderItem item : savedItems) {

            OrderResponse.OrderItemResponse responseItem =
                    new OrderResponse.OrderItemResponse();

            responseItem.setOrderId(item.getOrderId());
            responseItem.setProductId(item.getProductId());
            responseItem.setProductName(item.getProductName());
            responseItem.setQuantity(item.getQuantity());
            responseItem.setUnitPrice(item.getPrice());
            responseItem.setImage(item.getImage());
            responseItem.setPackSize(item.getPackSize());

            responseItems.add(responseItem);
        }

        response.setItems(responseItems);

        return response;
    }
}
