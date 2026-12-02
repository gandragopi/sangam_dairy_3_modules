package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.SupportTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SupportTicketRepository
        extends JpaRepository<SupportTicket, Long>,
                JpaSpecificationExecutor<SupportTicket> {
}
