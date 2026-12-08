package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.entity.OrderItem;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.OrderItemRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public OrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional
    public Order createOrder(OrderCreateRequest request) {

        if (request == null) {
            throw new IllegalArgumentException("Order request is required");
        }

        if (request.getCustomerName() == null ||
                request.getCustomerName().trim().isEmpty()) {
            throw new IllegalArgumentException("Customer name is required");
        }

        if (request.getTotalAmount() == null ||
                request.getTotalAmount() < 0) {
            throw new IllegalArgumentException("Valid total amount is required");
        }

        List<OrderCreateRequest.OrderItemRequest> items =
                request.getItems() == null
                        ? new ArrayList<>()
                        : request.getItems();

        for (OrderCreateRequest.OrderItemRequest item : items) {
            if (item == null ||
                    item.getProductId() == null ||
                    item.getProductId() <= 0 ||
                    item.getProductName() == null ||
                    item.getProductName().trim().isEmpty() ||
                    item.getProductName().length() > 255 ||
                    item.getPrice() == null ||
                    item.getPrice().signum() < 0 ||
                    item.getQuantity() == null ||
                    item.getQuantity() <= 0) {
                throw new IllegalArgumentException("Invalid order item details");
            }
        }

        Order order = new Order();

        order.setCustomerName(request.getCustomerName());
        order.setCustomerPhone(request.getPhone());
        order.setDeliveryAddress(request.getAddress());
        order.setTotalAmount(request.getTotalAmount());
        order.setPaymentMethod(request.getPaymentMethod());
        order.setPaymentStatus(
                request.getPaymentStatus() == null
                        ? "PENDING"
                        : request.getPaymentStatus());
        order.setTransactionId(request.getTransactionId());

        order.setOrderKey(
                request.getOrderKey() == null ||
                        request.getOrderKey().trim().isEmpty()
                        ? request.getPhone()
                        : request.getOrderKey());

        order.setStatus("PLACED");
        order.setCreatedAt(LocalDateTime.now());
        order.setOrderDate(LocalDateTime.now());

        // Database generates the Long order ID.
        Order savedOrder = orderRepository.save(order);

        List<OrderItem> orderItems = new ArrayList<>();

        for (OrderCreateRequest.OrderItemRequest itemRequest : items) {

            OrderItem item = new OrderItem();

            item.setOrderId(savedOrder.getId());
            item.setProductId(itemRequest.getProductId());
            item.setProductName(itemRequest.getProductName());
            item.setQuantity(itemRequest.getQuantity());
            item.setPrice(itemRequest.getPrice());
            item.setImage(itemRequest.getImage());
            item.setPackSize(itemRequest.getPackSize());

            orderItems.add(item);
        }

        orderItemRepository.saveAll(orderItems);

        return savedOrder;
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

