package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.Payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository
        extends JpaRepository<Payment, Long> {

    // Legacy queries retained temporarily for compatibility.

    Optional<Payment> findByPaymentReference(
            String paymentReference
    );

    List<Payment> findByOrderKey(
            String orderKey
    );

    boolean existsByPaymentReference(
            String paymentReference
    );

    Optional<Payment> findByOrderId(
            Long orderId
    );

    @Query("""
            SELECT p
            FROM Payment p, Order o
            WHERE p.orderId = o.id
              AND p.paymentReference = :paymentReference
              AND o.customerId = :customerId
              AND p.orderKey = o.orderKey
            """)
    Optional<Payment> findOwnedPaymentByReference(
            @Param("paymentReference")
            String paymentReference,

            @Param("customerId")
            String customerId
    );

    @Query("""
            SELECT p
            FROM Payment p, Order o
            WHERE p.orderId = o.id
              AND o.orderKey = :orderKey
              AND o.customerId = :customerId
              AND p.orderKey = o.orderKey
            ORDER BY p.id DESC
            """)
    List<Payment> findOwnedPaymentsByOrderKey(
            @Param("orderKey")
            String orderKey,

            @Param("customerId")
            String customerId
    );

    @Query("""
            SELECT p
            FROM Payment p
            WHERE p.orderKey = :orderKey
              AND p.orderId IS NULL
            """)
    List<Payment> findHistoricalPaymentsByOrderKey(
            @Param("orderKey")
            String orderKey
    );
}