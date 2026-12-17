package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportMessageRepository
        extends JpaRepository<SupportMessage, Long> {

    List<SupportMessage> findByCustomerKeyOrderByCreatedAtAsc(
            String customerKey
    );

    List<SupportMessage> findByTicketIdOrderByCreatedAtAscIdAsc(
            Long ticketId
    );

    List<SupportMessage>
            findByCustomerIdOrderByCreatedAtAscIdAsc(
                    String customerId
            );

    List<SupportMessage>
            findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                    Long ticketId,
                    String customerId
            );
}