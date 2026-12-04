package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.SupportTicketAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportTicketAuditRepository
        extends JpaRepository<SupportTicketAudit, Long> {

    List<SupportTicketAudit> findByTicketIdOrderByCreatedAtAscIdAsc(
            Long ticketId
    );
}