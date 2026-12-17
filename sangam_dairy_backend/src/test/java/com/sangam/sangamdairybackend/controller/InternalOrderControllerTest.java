package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.service.OrderService;
import com.sangam.sangamdairybackend.config.InternalServiceSecurityConfig;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalOrderController.class)
@Import(InternalServiceSecurityConfig.class)
@TestPropertySource(properties = {
    "INTERNAL_SERVICE_JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class InternalOrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderRepository orderRepository;

    @MockitoBean
    private OrderService orderService;

    @Test
    void rejectsRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/orders"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsGetAllOrdersWithReadScope() throws Exception {
        Order order = new Order();
        order.setId(101L);
        order.setCustomerName("Test Customer");
        order.setCustomerPhone("9876543210");
        order.setOrderKey("ORD-101");
        order.setTotalAmount(110.0);
        order.setStatus("PLACED");
        order.setPaymentStatus("PENDING");
        order.setPaymentMethod("Cash on Delivery");

        when(orderRepository.findAll()).thenReturn(List.of(order));

        mockMvc.perform(get("/api/internal/orders")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:read"
                    )
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(101))
            .andExpect(jsonPath("$[0].orderKey").value("ORD-101"))
            .andExpect(jsonPath("$[0].customerName").value("Test Customer"))
            .andExpect(jsonPath("$[0].customerPhone").value("9876543210"))
            .andExpect(jsonPath("$[0].totalAmount").value(110.0))
            .andExpect(jsonPath("$[0].status").value("PLACED"))
            .andExpect(jsonPath("$[0].paymentStatus").value("PENDING"));
    }

    @Test
    void rejectsGetAllOrdersWithWrongScope() throws Exception {
        mockMvc.perform(get("/api/internal/orders")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_products:read"
                    )
                )))
            .andExpect(status().isForbidden());
    }

    @Test
    void allowsGetOrderDetailsWithReadScope() throws Exception {
        OrderResponse response = new OrderResponse();
        response.setId(1L);
        response.setOrderKey("ORD-101");
        response.setSubtotal(new java.math.BigDecimal("70.00"));
        response.setDeliveryCharges(new java.math.BigDecimal("40.00"));
        response.setPaymentReference("PAY-101");
        response.setCustomerName("Test Customer");
        response.setTotalAmount(110.0);

        OrderResponse.OrderItemResponse item =
                new OrderResponse.OrderItemResponse();
        item.setProductId(1L);
        item.setProductName("Badam Milk");
        item.setQuantity(1);
        item.setUnitPrice(new java.math.BigDecimal("70.00"));
        response.setItems(List.of(item));

        when(orderService.getOrderDetails(1L)).thenReturn(response);

        mockMvc.perform(get("/api/internal/orders/1")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:read"
                    )
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.orderKey").value("ORD-101"))
            .andExpect(jsonPath("$.subtotal").value(70.00))
            .andExpect(jsonPath("$.deliveryCharges").value(40.00))
            .andExpect(jsonPath("$.paymentReference").value("PAY-101"))
            .andExpect(jsonPath("$.customerName").value("Test Customer"))
            .andExpect(jsonPath("$.totalAmount").value(110.0))
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].productName").value("Badam Milk"));
    }

    @Test
    void allowsStatusUpdateWithWriteScope() throws Exception {
        Order order = new Order();
        order.setStatus("PLACED");

        when(orderRepository.findById(1L))
            .thenReturn(Optional.of(order));

        when(orderRepository.save(any(Order.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/internal/orders/1/status")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:write"
                    )
                ))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DELIVERED\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void rejectsStatusUpdateWithReadOnlyScope() throws Exception {
        mockMvc.perform(put("/api/internal/orders/1/status")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:read"
                    )
                ))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DELIVERED\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void returnsNotFoundWhenOrderDoesNotExist() throws Exception {
        when(orderRepository.findById(999L))
            .thenReturn(Optional.empty());

        mockMvc.perform(put("/api/internal/orders/999/status")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:write"
                    )
                ))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DELIVERED\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void allowsGetOrdersByCustomerPhoneWithReadScope() throws Exception {
        Order order = new Order();
        order.setId(101L);
        order.setCustomerPhone("9876543210");

        OrderResponse response = new OrderResponse();
        response.setId(101L);
        response.setOrderKey("ORD-101");
        response.setCustomerName("Test Customer");
        response.setTotalAmount(110.0);

        OrderResponse.OrderItemResponse item =
                new OrderResponse.OrderItemResponse();
        item.setProductId(1L);
        item.setProductName("Badam Milk");
        item.setQuantity(1);
        item.setUnitPrice(new java.math.BigDecimal("70.00"));
        response.setItems(List.of(item));

        when(orderRepository.findByCustomerPhone("9876543210"))
            .thenReturn(List.of(order));

        when(orderService.getOrderDetails(101L))
            .thenReturn(response);

        mockMvc.perform(get("/api/internal/orders/customer/9876543210")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:read"
                    )
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(101))
            .andExpect(jsonPath("$[0].orderKey").value("ORD-101"))
            .andExpect(jsonPath("$[0].customerName").value("Test Customer"))
            .andExpect(jsonPath("$[0].totalAmount").value(110.0))
            .andExpect(jsonPath("$[0].items.length()").value(1))
            .andExpect(jsonPath("$[0].items[0].productName").value("Badam Milk"));
    }

    @Test
    void returnsEmptyListWhenCustomerHasNoOrders() throws Exception {
        when(orderRepository.findByCustomerPhone("9999999999"))
            .thenReturn(List.of());

        mockMvc.perform(get("/api/internal/orders/customer/9999999999")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_orders:read"
                    )
                )))
            .andExpect(status().isOk())
            .andExpect(content().json("[]"));
    }

    @Test
    void rejectsGetOrdersByCustomerPhoneWithWrongScope() throws Exception {
        mockMvc.perform(get("/api/internal/orders/customer/9876543210")
                .with(jwt().authorities(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "SCOPE_products:read"
                    )
                )))
            .andExpect(status().isForbidden());
    }
}