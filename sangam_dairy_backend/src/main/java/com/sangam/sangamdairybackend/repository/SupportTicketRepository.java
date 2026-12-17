package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.SupportTicket;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface SupportTicketRepository
        extends JpaRepository<SupportTicket, Long>,
                JpaSpecificationExecutor<SupportTicket> {

    Optional<SupportTicket> findByIdAndCustomerId(
            Long id,
            String customerId
    );

    Optional<SupportTicket>
            findFirstByCustomerIdAndStatusInOrderByIdDesc(
                    String customerId,
                    Collection<String> statuses
            );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t
            FROM SupportTicket t
            WHERE t.id = :ticketId
            """)
    Optional<SupportTicket> findByIdForUpdate(
            @Param("ticketId") Long ticketId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t
            FROM SupportTicket t
            WHERE t.id = :ticketId
              AND t.customerId = :customerId
            """)
    Optional<SupportTicket> findOwnedTicketForUpdate(
            @Param("ticketId") Long ticketId,
            @Param("customerId") String customerId
    );

    java.util.List<SupportTicket> findByCustomerIdOrderByIdDesc(
            String customerId
    );


    @Query("""
            SELECT t.id
            FROM SupportTicket t
            WHERE t.customerId = :customerId
              AND t.status IN :statuses
            ORDER BY t.id DESC
            """)
    java.util.List<Long> findLatestActiveTicketIds(
            @Param("customerId") String customerId,
            @Param("statuses") Collection<String> statuses,
            org.springframework.data.domain.Pageable pageable
    );

}
