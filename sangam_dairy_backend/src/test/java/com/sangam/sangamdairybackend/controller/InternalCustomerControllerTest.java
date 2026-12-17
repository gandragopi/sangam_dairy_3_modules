package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.config.InternalServiceSecurityConfig;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InternalCustomerController.class)
@Import(InternalServiceSecurityConfig.class)
@TestPropertySource(properties = {
    "INTERNAL_SERVICE_JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class InternalCustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerRepository customerRepository;

    private org.springframework.security.core.authority.SimpleGrantedAuthority authority(
            String scope) {
        return new org.springframework.security.core.authority.SimpleGrantedAuthority(
            "SCOPE_" + scope
        );
    }

    private Customer sampleCustomer() {
        Customer customer = new Customer();
        customer.setId("CUST-TEST123");
        customer.setName("Test Customer");
        customer.setEmail("test@example.com");
        customer.setPhone("9876543210");
        customer.setCity("Hyderabad");
        customer.setTotalOrders(5);
        customer.setTotalSpent(2500.0);
        customer.setJoinedDate(LocalDateTime.of(2026, 1, 10, 10, 30));
        customer.setActive(true);
        customer.setPassword("test-password");
        return customer;
    }

    @Test
    void rejectsRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/internal/customers"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsGetAllCustomersWithReadScopeAndExcludesPassword()
            throws Exception {

        when(customerRepository.findAll())
            .thenReturn(List.of(sampleCustomer()));

        mockMvc.perform(get("/api/internal/customers")
                .with(jwt().authorities(authority("customers:read"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("CUST-TEST123"))
            .andExpect(jsonPath("$[0].name").value("Test Customer"))
            .andExpect(jsonPath("$[0].email").value("test@example.com"))
            .andExpect(jsonPath("$[0].phone").value("9876543210"))
            .andExpect(jsonPath("$[0].city").value("Hyderabad"))
            .andExpect(jsonPath("$[0].totalOrders").value(5))
            .andExpect(jsonPath("$[0].totalSpent").value(2500.0))
            .andExpect(jsonPath("$[0].active").value(true))
            .andExpect(jsonPath("$[0].password").doesNotExist());
    }

    @Test
    void allowsGetCustomerByIdWithReadScopeAndExcludesPassword()
            throws Exception {

        when(customerRepository.findById("CUST-TEST123"))
            .thenReturn(Optional.of(sampleCustomer()));

        mockMvc.perform(get("/api/internal/customers/CUST-TEST123")
                .with(jwt().authorities(authority("customers:read"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("CUST-TEST123"))
            .andExpect(jsonPath("$.name").value("Test Customer"))
            .andExpect(jsonPath("$.email").value("test@example.com"))
            .andExpect(jsonPath("$.phone").value("9876543210"))
            .andExpect(jsonPath("$.city").value("Hyderabad"))
            .andExpect(jsonPath("$.totalOrders").value(5))
            .andExpect(jsonPath("$.totalSpent").value(2500.0))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void returnsNotFoundWhenCustomerDoesNotExist() throws Exception {
        when(customerRepository.findById("CUST-MISSING"))
            .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/internal/customers/CUST-MISSING")
                .with(jwt().authorities(authority("customers:read"))))
            .andExpect(status().isNotFound());
    }

    @Test
    void rejectsGetAllCustomersWithWrongScope() throws Exception {
        mockMvc.perform(get("/api/internal/customers")
                .with(jwt().authorities(authority("orders:read"))))
            .andExpect(status().isForbidden());

        verify(customerRepository, never()).findAll();
    }

    @Test
    void rejectsGetCustomerByIdWithWrongScope() throws Exception {
        mockMvc.perform(get("/api/internal/customers/CUST-TEST123")
                .with(jwt().authorities(authority("orders:read"))))
            .andExpect(status().isForbidden());

        verify(customerRepository, never()).findById(anyString());
    }
}