package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SupportMessageRepository
        extends JpaRepository<SupportMessage, Long> {

    List<SupportMessage> findByCustomerKeyOrderByCreatedAtAsc(
            String customerKey
    );

    List<SupportMessage> findByTicketIdOrderByCreatedAtAscIdAsc(
            Long ticketId
    );

    Page<SupportMessage> findByTicketIdAndCustomerKeyOrderByCreatedAtAscIdAsc(
            Long ticketId,
            String customerKey,
            Pageable pageable
    );
}
