package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.dto.CustomerResponse;
import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.repository.CustomerRepository;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/internal/customers")
public class InternalCustomerController {

    private final CustomerRepository customerRepository;

    public InternalCustomerController(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @GetMapping
    public List<CustomerResponse> getAllCustomers() {
        return customerRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerResponse> getCustomerById(
            @PathVariable String id) {

        return customerRepository.findById(id)
                .map(this::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    private CustomerResponse toResponse(Customer customer) {
        CustomerResponse response = new CustomerResponse();

        response.setId(customer.getId());
        response.setName(customer.getName());
        response.setEmail(customer.getEmail());
        response.setPhone(customer.getPhone());
        response.setCity(customer.getCity());
        response.setTotalOrders(customer.getTotalOrders());
        response.setTotalSpent(customer.getTotalSpent());
        response.setJoinedDate(customer.getJoinedDate());
        response.setActive(customer.getActive());

        return response;
    }
}