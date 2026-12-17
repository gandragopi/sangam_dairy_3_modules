package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.Address;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface AddressRepository
        extends JpaRepository<Address, Long> {

    List<Address> findByCustomerKey(
            String customerKey
    );

    Optional<Address> findByIdAndCustomerKey(
            Long id,
            String customerKey
    );

    @Modifying
    @Transactional
    @Query("""
            DELETE FROM Address a
            WHERE a.id = :addressId
              AND a.customerKey = :customerKey
            """)
    int deleteOwnedAddress(
            @Param("addressId") Long addressId,
            @Param("customerKey") String customerKey
    );
}