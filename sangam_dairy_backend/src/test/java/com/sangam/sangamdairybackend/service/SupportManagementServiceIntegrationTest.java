package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.SupportAssignmentRequest;
import com.sangam.sangamdairybackend.dto.SupportReplyRequest;
import com.sangam.sangamdairybackend.dto.SupportStatusRequest;
import com.sangam.sangamdairybackend.entity.SupportTicket;
import com.sangam.sangamdairybackend.repository.SupportMessageRepository;
import com.sangam.sangamdairybackend.repository.SupportTicketAuditRepository;
import com.sangam.sangamdairybackend.repository.SupportTicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_integration_test",
    "spring.datasource.username=postgres",
    "spring.datasource.password=${DB_TEST_PASSWORD}",
    "spring.flyway.enabled=false",
    "support.service-jwt.secret=U2FuZ2FtRGFpcnlJbnRlZ3JhdGlvblRlc3RTZWNyZXRLZXkzMkJ5dGVzISE=",
    "support.service-jwt.issuer=test-integration",
    "support.service-jwt.audience=test-integration-audience",
    "support.service-jwt.subject=test-integration-subject",
    "support.service-jwt.scope=test-integration-scope",
    "spring.jpa.hibernate.ddl-auto=validate"
})
@Transactional
class SupportManagementServiceIntegrationTest {

    @Autowired
    private SupportManagementService supportService;

    @Autowired
    private SupportTicketRepository ticketRepository;

    @Autowired
    private SupportMessageRepository messageRepository;

    @Autowired
    private SupportTicketAuditRepository auditRepository;

    private SupportTicket createTicket(String status) {
        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey("support-service-test-" + UUID.randomUUID());
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject("Support service integration test");
        ticket.setDescription("Testing support business flow");
        ticket.setStatus(status);
        return ticketRepository.saveAndFlush(ticket);
    }

    @Test
    void shouldPersistAdminReplyThroughService() {
        SupportTicket ticket = createTicket("OPEN");

        supportService.reply(
                ticket.getId(),
                new SupportReplyRequest(1001L, "  Integration test reply  ")
        );

        var messages = messageRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());

        assertEquals(1, messages.size());
        assertEquals(ticket.getId(), messages.get(0).getTicketId());
        assertEquals(ticket.getCustomerKey(), messages.get(0).getCustomerKey());
        assertEquals("ADMIN", messages.get(0).getSender());
        assertEquals(1001L, messages.get(0).getSenderAdminId());
        assertEquals("Integration test reply", messages.get(0).getMessage());
    }

    @Test
    void shouldUpdateTicketStatusAndPersistAudit() {
        SupportTicket ticket = createTicket("OPEN");

        supportService.updateStatus(
                ticket.getId(),
                new SupportStatusRequest("IN_PROGRESS", 1001L)
        );

        SupportTicket updated = ticketRepository.findById(ticket.getId())
                .orElseThrow();

        assertEquals("IN_PROGRESS", updated.getStatus());

        var audits = auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());

        assertEquals(1, audits.size());
        assertEquals("STATUS_CHANGED", audits.get(0).getAction());
        assertEquals(1001L, audits.get(0).getActorAdminId());
        assertEquals("OPEN", audits.get(0).getOldValue());
        assertEquals("IN_PROGRESS", audits.get(0).getNewValue());
    }

    @Test
    void shouldAssignTicketAndPersistAudit() {
        SupportTicket ticket = createTicket("OPEN");

        supportService.assignTicket(
                ticket.getId(),
                new SupportAssignmentRequest(2001L, 1001L)
        );

        SupportTicket updated = ticketRepository.findById(ticket.getId())
                .orElseThrow();

        assertEquals(2001L, updated.getAssignedAdminId());

        var audits = auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());

        assertEquals(1, audits.size());
        assertEquals("ASSIGNED", audits.get(0).getAction());
        assertEquals(1001L, audits.get(0).getActorAdminId());
        assertNull(audits.get(0).getOldValue());
        assertEquals("2001", audits.get(0).getNewValue());
    }

    @Test
    void shouldRejectReplyAndAssignmentForClosedTicket() {
        SupportTicket ticket = createTicket("CLOSED");

        assertThrows(
                ResponseStatusException.class,
                () -> supportService.reply(
                        ticket.getId(),
                        new SupportReplyRequest(1001L, "Closed ticket reply")
                )
        );

        assertThrows(
                ResponseStatusException.class,
                () -> supportService.assignTicket(
                        ticket.getId(),
                        new SupportAssignmentRequest(2001L, 1001L)
                )
        );

        assertTrue(messageRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId())
                .isEmpty());

        assertNull(ticketRepository.findById(ticket.getId())
                .orElseThrow().getAssignedAdminId());

        assertTrue(auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId())
                .isEmpty());
    }
}