package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.OrderCreateRequest;
import com.sangam.sangamdairybackend.dto.OrderResponse;
import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.entity.OrderItem;
import com.sangam.sangamdairybackend.entity.Payment;
import com.sangam.sangamdairybackend.entity.Product;
import com.sangam.sangamdairybackend.repository.OrderItemRepository;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.ProductRepository;
import com.sangam.sangamdairybackend.repository.PaymentRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private OrderService orderService;

    @Test
    void shouldCreateOrderWithMultipleItems() {
        OrderCreateRequest request = validRequest();

        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(100L);
            return order;
        });

        when(orderItemRepository.saveAll(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

Product firstProduct = mock(Product.class);
        when(firstProduct.isActive()).thenReturn(true);
        when(firstProduct.getPackSize()).thenReturn("500 ML");
        when(firstProduct.getPrice()).thenReturn(40.0);

        Product secondProduct = mock(Product.class);
        when(secondProduct.isActive()).thenReturn(true);
        when(secondProduct.getPackSize()).thenReturn("500 ML");
        when(secondProduct.getPrice()).thenReturn(30.0);

        when(productRepository.findById(1L))
                .thenReturn(Optional.of(firstProduct));

        when(productRepository.findById(3L))
                .thenReturn(Optional.of(secondProduct));

        Order result = orderService.createOrder(request);

        assertEquals(100L, result.getId());

        verify(orderRepository).save(any(Order.class));
        verify(paymentRepository).save(any(Payment.class));

        @SuppressWarnings("unchecked")
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);

        verify(orderItemRepository).saveAll(captor.capture());

        List<OrderItem> savedItems = captor.getValue();

        assertEquals(2, savedItems.size());
        assertEquals(100L, savedItems.get(0).getOrderId());
        assertEquals(100L, savedItems.get(1).getOrderId());
    }

    @Test
    void shouldRejectNullZeroAndNegativeProductIds() {
        for (Long productId : new Long[]{null, 0L, -1L}) {
            OrderCreateRequest request = validRequest();
            request.getItems().get(0).setProductId(productId);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> orderService.createOrder(request),
                    "Product ID " + productId + " should be rejected"
            );
        }

        verifyNoInteractions(orderRepository, orderItemRepository);
    }

    @Test
    void shouldRejectOrderWithEmptyItems() {
        OrderCreateRequest request = validRequest();
        request.setItems(List.of());

        assertThrows(
                IllegalArgumentException.class,
                () -> orderService.createOrder(request)
        );

        verifyNoInteractions(orderRepository, orderItemRepository);
    }

    @Test
    void shouldReturn404WhenOrderDoesNotExist() {
        when(orderRepository.findById(999L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.getOrderDetails(999L)
        );

        assertEquals(404, exception.getStatusCode().value());
    }

    @Test
    void shouldRetrieveLegacyOrderDetails() {
        Order order = new Order();
        order.setId(1L);
        order.setCustomerName("Legacy Customer");
        order.setOrderKey("9390736087");
        order.setTotalAmount(80.0);

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(1L)).thenReturn(List.of());

        OrderResponse response = orderService.getOrderDetails(1L);

        assertEquals(1L, response.getId());
        assertEquals("Legacy Customer", response.getCustomerName());
    }

    @Test
    void shouldReturnCompleteOrderDetailsWithCalculatedAmountsAndPaymentReference() {
        Order order = new Order();
        order.setId(101L);
        order.setCustomerName("Test Customer");
        order.setCustomerPhone("9876543210");
        order.setOrderKey("ORD-101");
        order.setTotalAmount(110.0);
        order.setStatus("PLACED");
        order.setPaymentStatus("PENDING");
        order.setPaymentMethod("Cash on Delivery");

        OrderItem firstItem = new OrderItem();
        firstItem.setOrderId(101L);
        firstItem.setProductId(1L);
        firstItem.setProductName("Badam Milk");
        firstItem.setQuantity(2);
        firstItem.setPrice(new BigDecimal("40.00"));

        OrderItem secondItem = new OrderItem();
        secondItem.setOrderId(101L);
        secondItem.setProductId(3L);
        secondItem.setProductName("Chocolate Milk");
        secondItem.setQuantity(1);
        secondItem.setPrice(new BigDecimal("30.00"));

        Payment payment = new Payment();
        payment.setPaymentReference("PAY-REF-101");
        payment.setOrderKey("ORD-101");

        when(orderRepository.findById(101L))
                .thenReturn(Optional.of(order));

        when(orderItemRepository.findByOrderId(101L))
                .thenReturn(List.of(firstItem, secondItem));

        when(paymentRepository.findHistoricalPaymentsByOrderKey("ORD-101"))
                .thenReturn(List.of(payment));

        OrderResponse response = orderService.getOrderDetails(101L);

        assertEquals(101L, response.getId());
        assertEquals("ORD-101", response.getOrderKey());
        assertEquals("Test Customer", response.getCustomerName());
        assertEquals(110.0, response.getTotalAmount());
        assertEquals(new BigDecimal("110.00"), response.getSubtotal());
        assertEquals(new BigDecimal("0.00"), response.getDeliveryCharges());
        assertEquals("PAY-REF-101", response.getPaymentReference());
        assertNotNull(response.getItems());
        assertEquals(2, response.getItems().size());
    }
    private OrderCreateRequest validRequest() {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setCustomerName("Test Customer");
        request.setPhone("9876543210");
        request.setAddress("Test Address");
        request.setOrderKey("test-order-100");
        request.setTotalAmount(110.0);
        request.setPaymentMethod("Cash on Delivery");
        request.setPaymentStatus("PENDING");

        OrderCreateRequest.OrderItemRequest first =
                createItem(1L, "Badam Milk", "40.00");

        OrderCreateRequest.OrderItemRequest second =
                createItem(3L, "Chocolate Milk", "30.00");

        request.setItems(List.of(first, second));
        return request;
    }

    private OrderCreateRequest.OrderItemRequest createItem(
            Long productId, String name, String price) {

        OrderCreateRequest.OrderItemRequest item =
                new OrderCreateRequest.OrderItemRequest();

        item.setProductId(productId);
        item.setProductName(name);
        item.setPrice(new BigDecimal(price));
        item.setPackSize("500 ML");
        item.setQuantity(1);

        return item;
    }
}
