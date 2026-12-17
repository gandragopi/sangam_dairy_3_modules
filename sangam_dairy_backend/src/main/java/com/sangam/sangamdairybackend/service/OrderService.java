package com.sangam.sangamdairybackend.service;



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

    private final ProductPricingService productPricingService = new ProductPricingService();
    private static final BigDecimal DELIVERY_FEE = new BigDecimal("40.00");
    private static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("500.00");

    @Transactional
    Order createOrder(OrderCreateRequest request) {

        return createOrderInternal(request, null);
    }

    @Transactional
    public Order createOwnedOrder(
            OrderCreateRequest request,
            String customerId) {

        if (customerId == null || customerId.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Customer authentication required."
            );
        }

        return createOrderInternal(request, customerId);
    }

    private Order createOrderInternal(
            OrderCreateRequest request,
            String customerId) {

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

            BigDecimal actualPrice = productPricingService.resolveProductPrice(product, item.getPackSize());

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
        order.setCustomerId(customerId);
        order.setCustomerName(request.getCustomerName());
        order.setCustomerPhone(request.getPhone());
        order.setDeliveryAddress(request.getAddress());
        order.setTotalAmount(calculatedTotal.doubleValue());
        order.setPaymentMethod(request.getPaymentMethod());
        if (customerId != null) {

            order.setPaymentStatus("PENDING");
            order.setTransactionId(null);

        } else {

            order.setPaymentStatus(
                    request.getPaymentStatus() == null
                            ? "PENDING"
                            : request.getPaymentStatus()
            );

            order.setTransactionId(
                    request.getTransactionId()
            );
        }
        String requestedOrderKey = request.getOrderKey();

        if (customerId != null) {

            requestedOrderKey = generateUniqueOrderKey();
        }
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
            item.setImage(
                    customerId != null
                            ? product.getImage()
                            : itemRequest.getImage()
            );
            item.setPackSize(itemRequest.getPackSize());
            orderItems.add(item);
        }

        orderItemRepository.saveAll(orderItems);

        if (savedOrder.getPaymentMethod() != null &&
                "Cash on Delivery".equalsIgnoreCase(
                        savedOrder.getPaymentMethod().trim())) {

            Payment payment = new Payment();
            LocalDateTime paymentTime = LocalDateTime.now();

            if (customerId != null) {

                payment.setOrderId(savedOrder.getId());

                payment.setPaymentReference(
                        generateUniquePaymentReference(
                                savedOrder.getId()
                        )
                );

            } else {

                payment.setPaymentReference(
                        "PAY-" + savedOrder.getId() + "-" +
                        UUID.randomUUID().toString()
                );
            }

            payment.setOrderKey(savedOrder.getOrderKey());
            payment.setAmount(calculatedTotal);
            payment.setPaymentMethod(savedOrder.getPaymentMethod());
            if (customerId != null) {

                payment.setStatus("PENDING");
                payment.setTransactionId(null);

            } else {

                payment.setStatus(savedOrder.getPaymentStatus());
                payment.setTransactionId(savedOrder.getTransactionId());
            }
            payment.setCreatedAt(paymentTime);
            payment.setUpdatedAt(paymentTime);

            paymentRepository.save(payment);
        }

        return savedOrder;
    }

    private String generateUniquePaymentReference(
            Long orderId) {

        if (orderId == null || orderId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to create payment."
            );
        }

        for (int attempt = 0; attempt < 5; attempt++) {

            String reference =
                    "PAY-" + orderId + "-" + UUID.randomUUID();

            if (!paymentRepository
                    .existsByPaymentReference(reference)) {

                return reference;
            }
        }

        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Unable to create payment."
        );
    }

    private String generateUniqueOrderKey() {

        for (int attempt = 0; attempt < 5; attempt++) {

            String key = "ORD-" + UUID.randomUUID();

            if (!orderRepository.existsByOrderKey(key)
                    && paymentRepository.findByOrderKey(key).isEmpty()) {

                return key;
            }
        }

        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Unable to create order."
        );
    }

    @Transactional(readOnly = true)
    public OrderResponse getOwnedOrderDetails(
            Long orderId,
            String customerId) {

        if (customerId == null || customerId.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Customer authentication required."
            );
        }

        Order order = orderRepository
                .findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Order not found."
                        )
                );

        return buildOrderDetails(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderDetails(Long orderId) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Order not found: " + orderId));

        return buildOrderDetails(order);
    }

    private OrderResponse buildOrderDetails(Order order) {

        Long orderId = order.getId();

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

        if (order.getCustomerId() != null) {

            paymentRepository.findByOrderId(orderId)
                    .filter(payment ->
                            java.util.Objects.equals(
                                    payment.getOrderKey(),
                                    order.getOrderKey()
                            )
                    )
                    .map(Payment::getPaymentReference)
                    .ifPresent(response::setPaymentReference);

        } else {

            paymentRepository
                    .findHistoricalPaymentsByOrderKey(
                            order.getOrderKey()
                    )
                    .stream()
                    .max(Comparator
                            .comparing(Payment::getUpdatedAt,
                                    Comparator.nullsFirst(
                                            Comparator.naturalOrder()))
                            .thenComparing(Payment::getCreatedAt,
                                    Comparator.nullsFirst(
                                            Comparator.naturalOrder())))
                    .map(Payment::getPaymentReference)
                    .ifPresent(response::setPaymentReference);
        }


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
