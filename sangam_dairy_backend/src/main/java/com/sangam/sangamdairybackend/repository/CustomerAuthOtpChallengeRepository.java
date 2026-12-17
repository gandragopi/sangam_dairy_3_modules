package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.CustomerAuthOtpChallenge;
import com.sangam.sangamdairybackend.enums.CustomerOtpChannel;
import com.sangam.sangamdairybackend.enums.CustomerOtpPurpose;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAuthOtpChallengeRepository
        extends JpaRepository<CustomerAuthOtpChallenge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c
            FROM CustomerAuthOtpChallenge c
            WHERE c.challengeId = :challengeId
              AND c.channel = :channel
              AND c.purpose = :purpose
              AND c.destination = :destination
            """)
    Optional<CustomerAuthOtpChallenge> findChallengeForUpdate(
            @Param("challengeId") UUID challengeId,
            @Param("channel") CustomerOtpChannel channel,
            @Param("purpose") CustomerOtpPurpose purpose,
            @Param("destination") String destination
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c
            FROM CustomerAuthOtpChallenge c
            WHERE c.channel = :channel
              AND c.destination = :destination
              AND c.purpose = :purpose
              AND c.invalidatedAt IS NULL
              AND c.consumedAt IS NULL
            """)
    Optional<CustomerAuthOtpChallenge> findCurrentChallengeForUpdate(
            @Param("channel") CustomerOtpChannel channel,
            @Param("destination") String destination,
            @Param("purpose") CustomerOtpPurpose purpose
    );

    Optional<CustomerAuthOtpChallenge>
    findFirstByChannelAndDestinationOrderByCreatedAtDescChallengeIdDesc(
            CustomerOtpChannel channel,
            String destination
    );

    long countByChannelAndDestinationAndCreatedAtAfter(
            CustomerOtpChannel channel,
            String destination,
            Instant createdAt
    );

    long countByCustomerIdAndCreatedAtAfter(
            String customerId,
            Instant createdAt
    );

    @Query("""
            SELECT COALESCE(SUM(c.failedAttempts), 0)
            FROM CustomerAuthOtpChallenge c
            WHERE c.channel = :channel
              AND c.destination = :destination
              AND c.createdAt >= :since
            """)
    long sumFailedAttemptsByDestinationSince(
            @Param("channel") CustomerOtpChannel channel,
            @Param("destination") String destination,
            @Param("since") Instant since
    );

    @Query("""
            SELECT COALESCE(SUM(c.failedAttempts), 0)
            FROM CustomerAuthOtpChallenge c
            WHERE c.customerId = :customerId
              AND c.createdAt >= :since
            """)
    long sumFailedAttemptsByCustomerSince(
            @Param("customerId") String customerId,
            @Param("since") Instant since
    );
}