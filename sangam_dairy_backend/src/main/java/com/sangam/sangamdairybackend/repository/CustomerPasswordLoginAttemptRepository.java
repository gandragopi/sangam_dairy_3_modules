package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.CustomerPasswordLoginAttempt;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CustomerPasswordLoginAttemptRepository
        extends JpaRepository<CustomerPasswordLoginAttempt, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT a
            FROM CustomerPasswordLoginAttempt a
            WHERE a.customerId = :customerId
            """)
    Optional<CustomerPasswordLoginAttempt> findAttemptForUpdate(
            @Param("customerId") String customerId
    );
}
