package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Order;
import com.sangam.sangamdairybackend.entity.Payment;
import com.sangam.sangamdairybackend.repository.OrderRepository;
import com.sangam.sangamdairybackend.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private PaymentController paymentController;

    @Test
    void rejectsUnknownOrderKey() {
        PaymentController.PaymentRequest request = validRequest();

        when(orderRepository.findByOrderKey("UNKNOWN"))
                .thenReturn(Optional.empty());

        request.setOrderKey("UNKNOWN");

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentController.createPayment(request)
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createsPaymentForExistingOrder() {
        PaymentController.PaymentRequest request = validRequest();

        Order order = createOrder(500.0);

        when(orderRepository.findByOrderKey("ORDER-1"))
                .thenReturn(Optional.of(order));

        when(paymentRepository.findByPaymentReference("PAY-1"))
                .thenReturn(Optional.empty());

        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Payment result = paymentController.createPayment(request);

        assertNotNull(result);
        assertEquals("ORDER-1", result.getOrderKey());
        assertEquals("PAY-1", result.getPaymentReference());
        assertEquals(new BigDecimal("500.00"), result.getAmount());
        assertEquals("UPI", result.getPaymentMethod());
        assertEquals("PENDING", result.getStatus());

        verify(paymentRepository).save(any(Payment.class));
    }

    @Test
    void rejectsDuplicatePaymentReference() {
        PaymentController.PaymentRequest request = validRequest();

        Order order = createOrder(500.0);

        when(orderRepository.findByOrderKey("ORDER-1"))
                .thenReturn(Optional.of(order));

        when(paymentRepository.findByPaymentReference("PAY-1"))
                .thenReturn(Optional.of(new Payment()));

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentController.createPayment(request)
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void rejectsPaymentAmountDifferentFromOrderTotal() {
        PaymentController.PaymentRequest request = validRequest();
        request.setAmount(new BigDecimal("400.00"));

        Order order = createOrder(500.0);

        when(orderRepository.findByOrderKey("ORDER-1"))
                .thenReturn(Optional.of(order));

        assertThrows(
                IllegalArgumentException.class,
                () -> paymentController.createPayment(request)
        );

        verify(paymentRepository, never()).save(any(Payment.class));
        verify(paymentRepository, never())
                .findByPaymentReference(any());
    }

    private Order createOrder(Double totalAmount) {
        Order order = new Order();
        order.setTotalAmount(totalAmount);
        return order;
    }

    private PaymentController.PaymentRequest validRequest() {
        PaymentController.PaymentRequest request =
                new PaymentController.PaymentRequest();

        request.setOrderKey("ORDER-1");
        request.setPaymentReference("PAY-1");
        request.setAmount(new BigDecimal("500.00"));
        request.setPaymentMethod("UPI");

        return request;
    }
}