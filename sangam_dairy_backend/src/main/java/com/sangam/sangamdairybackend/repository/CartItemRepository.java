package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.CartItem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository
        extends JpaRepository<CartItem, Long> {



    List<CartItem> findByCustomerIdOrderByIdAsc(
            String customerId
    );

    Optional<CartItem> findByIdAndCustomerId(
            Long id,
            String customerId
    );

    Optional<CartItem> findByCustomerIdAndProductIdAndPackSize(
            String customerId,
            Long productId,
            String packSize
    );

    long countByCustomerId(String customerId);

    @Modifying
    @Transactional
    @Query("""
            DELETE FROM CartItem c
            WHERE c.id = :itemId
              AND c.customerId = :customerId
            """)
    int deleteOwnedCartItem(
            @Param("itemId") Long itemId,
            @Param("customerId") String customerId
    );

    @Modifying
    @Transactional
    @Query("""
            DELETE FROM CartItem c
            WHERE c.customerId = :customerId
            """)
    int deleteOwnedCart(
            @Param("customerId") String customerId
    );
}