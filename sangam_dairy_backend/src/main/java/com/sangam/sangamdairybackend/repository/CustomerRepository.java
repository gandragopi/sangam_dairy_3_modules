package com.sangam.sangamdairybackend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;


import com.sangam.sangamdairybackend.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

@SuppressWarnings("all")
public interface CustomerRepository extends JpaRepository<Customer, String> {

    Optional<Customer> findByPhone(String phone);

    Optional<Customer> findByEmail(String email);

    List<Customer> findByNameContainingIgnoreCaseOrEmailContainingIgnoreCase(
            String name,
            String email
    );


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c
            FROM Customer c
            WHERE c.id = :customerId
            """)
    Optional<Customer> findCustomerByIdForUpdate(
            @Param("customerId") String customerId
    );

    @Query("""
            SELECT c
            FROM Customer c
            WHERE LOWER(TRIM(c.email)) = :email
              AND c.emailVerified = true
              AND c.active = true
            """)
    Optional<Customer> findActiveVerifiedCustomerByEmail(
            @Param("email") String email
    );

    @Query("""
            SELECT c
            FROM Customer c
            WHERE c.phone = :phone
              AND c.mobileVerified = true
              AND c.active = true
            """)
    Optional<Customer> findActiveVerifiedCustomerByPhone(
            @Param("phone") String phone
    );

    @Query("""
            SELECT COUNT(c)
            FROM Customer c
            WHERE LOWER(TRIM(c.email)) = :email
            """)
    long countByNormalizedEmail(
            @Param("email") String email
    );

    boolean existsByPhone(String phone);

}