package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.EmailOtp;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

public interface EmailOtpRepository
        extends JpaRepository<EmailOtp, Long> {

    Optional<EmailOtp>
            findTopByEmailOrderByCreatedAtDesc(String email);

    Optional<EmailOtp>
            findFirstByEmailOrderByCreatedAtDescIdDesc(
                    String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM EmailOtp o
            WHERE o.challengeId = :challengeId
            AND o.email = :email
            """)
    Optional<EmailOtp> findChallengeForUpdate(
            @Param("challengeId") UUID challengeId,
            @Param("email") String email
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM EmailOtp o
            WHERE o.email = :email
            AND o.invalidatedAt IS NULL
            AND o.verificationTokenConsumedAt IS NULL
            """)
    Optional<EmailOtp> findCurrentChallengeForUpdate(
            @Param("email") String email
    );

    long countByEmailAndCreatedAtAfter(
            String email,
            LocalDateTime createdAt
    );
}