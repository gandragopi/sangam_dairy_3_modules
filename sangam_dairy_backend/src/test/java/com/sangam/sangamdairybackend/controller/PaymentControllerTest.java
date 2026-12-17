package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Payment;
import com.sangam.sangamdairybackend.service.CustomerPaymentService;
import com.sangam.sangamdairybackend.exception.GlobalExceptionHandler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private CustomerPaymentService paymentService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new PaymentController(paymentService)
                )
                .setControllerAdvice(
                        new GlobalExceptionHandler()
                )
                .setCustomArgumentResolvers(
                        new org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver()
                )
                .build();
    }

    private Payment payment() {

        Payment payment = new Payment();

        payment.setId(1L);
        payment.setOrderId(101L);
        payment.setOrderKey("ORDER-1");
        payment.setPaymentReference("PAY-1");
        payment.setAmount(new BigDecimal("500.00"));
        payment.setPaymentMethod("Cash on Delivery");
        payment.setStatus("PENDING");

        return payment;
    }

    @Test
    void returnsPaymentWithNoStoreHeader()
            throws Exception {

        when(paymentService.getPayment(
                nullable(Jwt.class),
                eq("PAY-1")
        )).thenReturn(payment());

        mockMvc.perform(
                get("/api/payments/PAY-1")
        )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath(
                        "$.paymentReference").value("PAY-1"))
                .andExpect(jsonPath(
                        "$.amount").value(500.00))
                .andExpect(jsonPath(
                        "$.status").value("PENDING"));
    }

    @Test
    void doesNotExposeInternalOrderId()
            throws Exception {

        when(paymentService.getPayment(
                nullable(Jwt.class),
                eq("PAY-1")
        )).thenReturn(payment());

        mockMvc.perform(
                get("/api/payments/PAY-1")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").doesNotExist());
    }

    @Test
    void returnsOrderPaymentsWithNoStoreHeader()
            throws Exception {

        when(paymentService.getPaymentsByOrderKey(
                nullable(Jwt.class),
                eq("ORDER-1")
        )).thenReturn(List.of(payment()));

        mockMvc.perform(
                get("/api/payments/order/ORDER-1")
        )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath(
                        "$[0].paymentReference").value("PAY-1"));
    }

    @Test
    void returnsEmptyListForOwnedOrderWithoutPayments()
            throws Exception {

        when(paymentService.getPaymentsByOrderKey(
                nullable(Jwt.class),
                eq("ORDER-1")
        )).thenReturn(List.of());

        mockMvc.perform(
                get("/api/payments/order/ORDER-1")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void returnsNotFoundForUnavailablePayment()
            throws Exception {

        when(paymentService.getPayment(
                nullable(Jwt.class),
                eq("UNKNOWN")
        )).thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Internal details must not be exposed."
        ));

        mockMvc.perform(
                get("/api/payments/UNKNOWN")
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error")
                        .value("Resource not found."));
    }

    @Test
    void returnsNotFoundForUnavailableOrder()
            throws Exception {

        when(paymentService.getPaymentsByOrderKey(
                nullable(Jwt.class),
                eq("UNKNOWN")
        )).thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND
        ));

        mockMvc.perform(
                get("/api/payments/order/UNKNOWN")
        )
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsUnauthorizedWhenServiceRejectsAuthentication()
            throws Exception {

        when(paymentService.getPayment(
                nullable(Jwt.class),
                eq("PAY-1")
        )).thenThrow(new ResponseStatusException(
                HttpStatus.UNAUTHORIZED
        ));

        mockMvc.perform(
                get("/api/payments/PAY-1")
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsBadRequestForInvalidReference()
            throws Exception {

        when(paymentService.getPayment(
                nullable(Jwt.class),
                anyString()
        )).thenThrow(new ResponseStatusException(
                HttpStatus.BAD_REQUEST
        ));

        mockMvc.perform(
                get("/api/payments/INVALID")
        )
                .andExpect(status().isBadRequest());
    }

    @Test
    void directPaymentCreationMappingIsRemoved()
            throws Exception {

        mockMvc.perform(
                post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isNotFound());

        verifyNoInteractions(paymentService);
    }

    @Test
    void directPaymentSuccessMappingIsRemoved()
            throws Exception {

        mockMvc.perform(
                post("/api/payments/PAY-1/success")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isNotFound());

        verifyNoInteractions(paymentService);
    }

    @Test
    void directPaymentFailureMappingIsRemoved()
            throws Exception {

        mockMvc.perform(
                post("/api/payments/PAY-1/failed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isNotFound());

        verifyNoInteractions(paymentService);
    }

    @Test
    void paymentUpdateMappingIsNotAvailable()
            throws Exception {

        mockMvc.perform(
                put("/api/payments/PAY-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(paymentService);
    }

    @Test
    void paymentDeletionMappingIsNotAvailable()
            throws Exception {

        mockMvc.perform(
                delete("/api/payments/PAY-1")
        )
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(paymentService);
    }
}