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

@org.springframework.test.context.ContextConfiguration(
    initializers = com.sangam.sangamdairybackend.config.TestDatabaseSafetyInitializer.class
)
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5432/sangam_dairy_customer_security_test",
    "spring.datasource.username=sangam_dairy_customer_security_test_user",
    "spring.datasource.password=${CUSTOMER_SECURITY_TEST_DB_PASSWORD}",
    "spring.flyway.enabled=true",
    "spring.flyway.clean-disabled=true",
    "spring.flyway.validate-on-migrate=true",
    "spring.flyway.baseline-on-migrate=false",
    "spring.flyway.out-of-order=false",
    "spring.sql.init.mode=never",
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
        String customerKey = createVerifiedCustomer();

        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey(customerKey);
        ticket.setCustomerId(customerKey);
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject("Repository integration test");
        ticket.setDescription("Testing PostgreSQL persistence");
        ticket.setStatus("OPEN");

        SupportTicket saved = ticketRepository.saveAndFlush(ticket);

        assertNotNull(saved.getId());

        SupportTicket retrieved = ticketRepository.findById(saved.getId())
                .orElseThrow();

        assertEquals(customerKey, retrieved.getCustomerKey());
        assertEquals(customerKey, retrieved.getCustomerId());
        assertEquals("OPEN", retrieved.getStatus());
    }

    @Test
    void shouldPersistAndRetrieveSupportMessages() {
        String customerKey = createVerifiedCustomer();

        SupportTicket ticket = new SupportTicket();
        ticket.setCustomerKey(customerKey);
        ticket.setCustomerId(customerKey);
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject("Message integration test");
        ticket.setDescription("Testing support message persistence");
        ticket.setStatus("OPEN");

        SupportTicket savedTicket = ticketRepository.saveAndFlush(ticket);

        SupportMessage message = new SupportMessage();
        message.setCustomerKey(customerKey);
        message.setCustomerId(customerKey);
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
        String customerId = createVerifiedCustomer();
        ticket.setCustomerKey(customerId);
        ticket.setCustomerId(customerId);
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject("Audit integration test");
        ticket.setDescription("Testing support audit persistence");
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

    @Autowired
    private com.sangam.sangamdairybackend.repository.CustomerRepository
            customerRepository;

    @Autowired
    private com.sangam.sangamdairybackend.service.CustomerPasswordSecurityService
            passwordSecurityService;

    private String createVerifiedCustomer() {

        String phone = "9" + String.format(
                java.util.Locale.ROOT,
                "%09d",
                java.util.concurrent.ThreadLocalRandom.current()
                        .nextInt(1000000000)
        );

        assertFalse(customerRepository.existsByPhone(phone));

        var customer =
                new com.sangam.sangamdairybackend.entity.Customer();

        customer.setName("Support Integration Customer");
        customer.setPhone(phone);
        customer.setEmail(UUID.randomUUID() + "@example.test");

        customer.setPassword(
                passwordSecurityService.encodeNewPassword(
                        UUID.randomUUID().toString()
                )
        );

        var now = java.time.Instant.now()
                .truncatedTo(java.time.temporal.ChronoUnit.MICROS);

        customer.setActive(true);
        customer.setEmailVerified(true);
        customer.setEmailVerifiedAt(now);
        customer.setMobileVerified(true);
        customer.setMobileVerifiedAt(now);
        customer.setPasswordChangedAt(now);
        customer.setTokenVersion(0L);
        customer.setTotalOrders(0);
        customer.setTotalSpent(0.0);

        return customerRepository.saveAndFlush(customer).getId();
    }


    @Test
    void shouldRestrictSupportQueriesToVerifiedOwner() {

        String ownerId = createVerifiedCustomer();
        String otherCustomerId = createVerifiedCustomer();

        SupportTicket ticket = new SupportTicket();

        ticket.setCustomerKey(ownerId);
        ticket.setCustomerId(ownerId);
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject("Ownership integration test");
        ticket.setDescription("Testing verified ticket ownership");
        ticket.setStatus("OPEN");

        SupportTicket saved = ticketRepository.saveAndFlush(ticket);

        SupportMessage message = new SupportMessage();

        message.setTicketId(saved.getId());
        message.setCustomerKey(ownerId);
        message.setCustomerId(ownerId);
        message.setSender("CUSTOMER");
        message.setMessage("Customer ownership test");

        messageRepository.saveAndFlush(message);

        assertTrue(ticketRepository
                .findByIdAndCustomerId(saved.getId(), ownerId)
                .isPresent());

        assertTrue(ticketRepository
                .findByIdAndCustomerId(
                        saved.getId(),
                        otherCustomerId
                )
                .isEmpty());

        assertTrue(ticketRepository
                .findOwnedTicketForUpdate(saved.getId(), ownerId)
                .isPresent());

        assertTrue(ticketRepository
                .findOwnedTicketForUpdate(
                        saved.getId(),
                        otherCustomerId
                )
                .isEmpty());

        assertEquals(
                1,
                messageRepository
                        .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                                saved.getId(),
                                ownerId
                        )
                        .size()
        );

        assertTrue(messageRepository
                .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                        saved.getId(),
                        otherCustomerId
                )
                .isEmpty());

        assertEquals(
                java.util.List.of(saved.getId()),
                ticketRepository.findLatestActiveTicketIds(
                        ownerId,
                        java.util.List.of("OPEN", "IN_PROGRESS"),
                        org.springframework.data.domain.PageRequest.of(0, 1)
                )
        );

        assertTrue(ticketRepository.findLatestActiveTicketIds(
                otherCustomerId,
                java.util.List.of("OPEN", "IN_PROGRESS"),
                org.springframework.data.domain.PageRequest.of(0, 1)
        ).isEmpty());
    }

}
