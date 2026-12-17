package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.Order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderRepository
        extends JpaRepository<Order, Long> {

    List<Order> findByCustomerPhone(
            String customerPhone
    );

    List<Order> findByStatus(
            String status
    );

    boolean existsByOrderKey(
            String orderKey
    );

    Optional<Order> findByOrderKey(
            String orderKey
    );

    List<Order> findByCustomerIdOrderByIdDesc(
            String customerId
    );

    Optional<Order> findByIdAndCustomerId(
            Long id,
            String customerId
    );

    Optional<Order> findByOrderKeyAndCustomerId(
            String orderKey,
            String customerId
    );

    List<Order> findByCustomerIdAndCustomerPhoneOrderByIdDesc(
            String customerId,
            String customerPhone
    );
}