package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.SupportMessage;
import com.sangam.sangamdairybackend.entity.SupportTicket;
import com.sangam.sangamdairybackend.entity.SupportTicketAudit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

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
class SupportRepositoryIntegrationTest {

    @Autowired
    private SupportTicketRepository ticketRepository;

    @Autowired
    private SupportMessageRepository messageRepository;

    @Autowired
    private SupportTicketAuditRepository auditRepository;

    @Test
    void shouldPersistAndRetrieveSupportTicket() {
        String customerKey = "support-test-" + UUID.randomUUID();

        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey(customerKey);
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject("Repository integration test");
        ticket.setDescription("Testing PostgreSQL persistence");
        ticket.setStatus("OPEN");

        SupportTicket saved = ticketRepository.saveAndFlush(ticket);

        assertNotNull(saved.getId());

        SupportTicket retrieved = ticketRepository.findById(saved.getId())
                .orElseThrow();

        assertEquals(customerKey, retrieved.getCustomerKey());
        assertEquals("OPEN", retrieved.getStatus());
    }

    @Test
    void shouldPersistAndRetrieveSupportMessages() {
        String customerKey = "support-test-" + UUID.randomUUID();

        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey(customerKey);
        ticket.setSubject("Message integration test");
        ticket.setStatus("OPEN");

        SupportTicket savedTicket = ticketRepository.saveAndFlush(ticket);

        SupportMessage message = new SupportMessage();
        message.setCustomerKey(customerKey);
        message.setTicketId(savedTicket.getId());
        message.setSender("ADMIN");
        message.setSenderAdminId(1001L);
        message.setMessage("Integration test reply");

        messageRepository.saveAndFlush(message);

        assertTrue(messageRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(savedTicket.getId())
                .stream()
                .anyMatch(m -> "Integration test reply".equals(m.getMessage())));

        assertTrue(messageRepository
                .findByCustomerKeyOrderByCreatedAtAsc(customerKey)
                .stream()
                .anyMatch(m -> savedTicket.getId().equals(m.getTicketId())));
    }

    @Test
    void shouldPersistAndRetrieveSupportTicketAudit() {
        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey("support-test-" + UUID.randomUUID());
        ticket.setSubject("Audit integration test");
        ticket.setStatus("OPEN");

        SupportTicket savedTicket = ticketRepository.saveAndFlush(ticket);

        SupportTicketAudit audit = new SupportTicketAudit();
        audit.setTicketId(savedTicket.getId());
        audit.setAction("STATUS_CHANGED");
        audit.setActorAdminId(1001L);
        audit.setOldValue("OPEN");
        audit.setNewValue("IN_PROGRESS");

        auditRepository.saveAndFlush(audit);

        var audits = auditRepository
                .findByTicketIdOrderByCreatedAtAscIdAsc(savedTicket.getId());

        assertEquals(1, audits.size());
        assertEquals("STATUS_CHANGED", audits.get(0).getAction());
        assertEquals("OPEN", audits.get(0).getOldValue());
        assertEquals("IN_PROGRESS", audits.get(0).getNewValue());
    }
}