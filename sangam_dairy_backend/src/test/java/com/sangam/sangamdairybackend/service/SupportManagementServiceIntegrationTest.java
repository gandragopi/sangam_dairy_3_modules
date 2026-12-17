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
class SupportManagementServiceIntegrationTest {

    @Autowired
    private SupportManagementService supportService;

    @Autowired
    private SupportTicketRepository ticketRepository;

    @Autowired
    private SupportMessageRepository messageRepository;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private SupportTicketAuditRepository auditRepository;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager
            transactionManager;

    private SupportTicket createTicket(String status) {
        SupportTicket ticket = new SupportTicket();
        String customerId = createVerifiedCustomer();
        ticket.setCustomerKey(customerId);
        ticket.setCustomerId(customerId);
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
        assertEquals(ticket.getCustomerId(), messages.get(0).getCustomerId());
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

    @Autowired
    private com.sangam.sangamdairybackend.repository.CustomerRepository
            customerRepository;

    @Autowired
    private com.sangam.sangamdairybackend.service.CustomerPasswordSecurityService
            passwordSecurityService;

    private String createVerifiedCustomer() {
        return createVerifiedCustomer("Support Integration Customer");
    }

    private String createVerifiedCustomer(String customerName) {

        String phone = "9" + String.format(
                java.util.Locale.ROOT,
                "%09d",
                java.util.concurrent.ThreadLocalRandom.current()
                        .nextInt(1000000000)
        );

        assertFalse(customerRepository.existsByPhone(phone));

        var customer =
                new com.sangam.sangamdairybackend.entity.Customer();

        customer.setName(customerName);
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


    private SupportTicket createTicketAt(
            String subject,
            String timestamp
    ) {

        String customerId = createVerifiedCustomer(subject);

        SupportTicket ticket = new SupportTicket();

        ticket.setCustomerId(customerId);
        ticket.setCustomerKey(customerId);
        ticket.setCategory("INTEGRATION_TEST");
        ticket.setSubject(subject);
        ticket.setDescription("Support timestamp boundary test");
        ticket.setStatus("OPEN");

        java.time.Instant instant =
                java.time.Instant.parse(timestamp);

        ticket.setCreatedAt(instant);
        ticket.setUpdatedAt(instant);

        return ticketRepository.saveAndFlush(ticket);
    }

    @Test
    void shouldIncludeEntireBusinessDate() {

        String marker = "DATE-" + UUID.randomUUID();

        SupportTicket before = createTicketAt(
                marker,
                "2026-12-15T18:29:59.999999Z"
        );

        SupportTicket start = createTicketAt(
                marker,
                "2026-12-15T18:30:00Z"
        );

        SupportTicket middle = createTicketAt(
                marker,
                "2026-12-16T06:30:00Z"
        );

        SupportTicket end = createTicketAt(
                marker,
                "2026-12-16T18:29:59.999999Z"
        );

        SupportTicket after = createTicketAt(
                marker,
                "2026-12-16T18:30:00Z"
        );

        java.time.LocalDate date =
                java.time.LocalDate.of(2026, 12, 16);

        var result = supportService.getTickets(
                null,
                marker,
                null,
                null,
                date,
                date,
                0,
                20
        );

        var ids = result.content().stream()
                .map(ticket -> ticket.id())
                .toList();

        assertEquals(3, ids.size());

        assertTrue(ids.contains(start.getId()));
        assertTrue(ids.contains(middle.getId()));
        assertTrue(ids.contains(end.getId()));

        assertFalse(ids.contains(before.getId()));
        assertFalse(ids.contains(after.getId()));
    }

    @Test
    void shouldApplyInclusiveStartDateWithoutEndDate() {

        String marker = "FROM-" + UUID.randomUUID();

        SupportTicket before = createTicketAt(
                marker,
                "2026-12-15T18:29:59.999999Z"
        );

        SupportTicket start = createTicketAt(
                marker,
                "2026-12-15T18:30:00Z"
        );

        SupportTicket later = createTicketAt(
                marker,
                "2026-12-17T00:00:00Z"
        );

        var result = supportService.getTickets(
                null,
                marker,
                null,
                null,
                java.time.LocalDate.of(2026, 12, 16),
                null,
                0,
                20
        );

        var ids = result.content().stream()
                .map(ticket -> ticket.id())
                .toList();

        assertEquals(2, ids.size());

        assertTrue(ids.contains(start.getId()));
        assertTrue(ids.contains(later.getId()));
        assertFalse(ids.contains(before.getId()));
    }

    @Test
    void shouldApplyExclusiveNextDayWithoutStartDate() {

        String marker = "TO-" + UUID.randomUUID();

        SupportTicket earlier = createTicketAt(
                marker,
                "2026-12-15T00:00:00Z"
        );

        SupportTicket end = createTicketAt(
                marker,
                "2026-12-16T18:29:59.999999Z"
        );

        SupportTicket after = createTicketAt(
                marker,
                "2026-12-16T18:30:00Z"
        );

        var result = supportService.getTickets(
                null,
                marker,
                null,
                null,
                null,
                java.time.LocalDate.of(2026, 12, 16),
                0,
                20
        );

        var ids = result.content().stream()
                .map(ticket -> ticket.id())
                .toList();

        assertEquals(2, ids.size());

        assertTrue(ids.contains(earlier.getId()));
        assertTrue(ids.contains(end.getId()));
        assertFalse(ids.contains(after.getId()));
    }


    @Test
    @Transactional(propagation =
            org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void shouldRollBackStatusWhenAuditPersistenceFails() {

        verifyAuditFailureRollback(false);
    }

    @Test
    @Transactional(propagation =
            org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void shouldRollBackAssignmentWhenAuditPersistenceFails() {

        verifyAuditFailureRollback(true);
    }

    private void verifyAuditFailureRollback(boolean assignment) {

        var transaction =
                new org.springframework.transaction.support.TransactionTemplate(
                        transactionManager
                );

        SupportTicket original = java.util.Objects.requireNonNull(
                transaction.execute(status -> createTicket("OPEN"))
        );

        Long ticketId = original.getId();
        String customerId = original.getCustomerId();

        try {
            var before = java.util.Objects.requireNonNull(
                    transaction.execute(status ->
                            ticketRepository.findById(ticketId).orElseThrow())
            );

            var failure = new IllegalStateException(
                    "Synthetic audit persistence failure"
            );

            org.mockito.Mockito.doThrow(failure)
                    .when(auditRepository)
                    .save(org.mockito.ArgumentMatchers.any(
                            com.sangam.sangamdairybackend.entity.SupportTicketAudit.class
                    ));

            var actual = assertThrows(
                    IllegalStateException.class,
                    () -> {
                        if (assignment) {
                            supportService.assignTicket(
                                    ticketId,
                                    new SupportAssignmentRequest(2001L, 1001L)
                            );
                        } else {
                            supportService.updateStatus(
                                    ticketId,
                                    new SupportStatusRequest("IN_PROGRESS", 1001L)
                            );
                        }
                    }
            );

            assertSame(failure, actual);

            org.mockito.Mockito.verify(auditRepository)
                    .save(org.mockito.ArgumentMatchers.any(
                            com.sangam.sangamdairybackend.entity.SupportTicketAudit.class
                    ));

            transaction.executeWithoutResult(status -> {

                SupportTicket persisted = ticketRepository
                        .findById(ticketId)
                        .orElseThrow();

                assertEquals(before.getStatus(), persisted.getStatus());

                assertEquals(
                        before.getAssignedAdminId(),
                        persisted.getAssignedAdminId()
                );

                assertEquals(
                        before.getUpdatedAt(),
                        persisted.getUpdatedAt()
                );

                assertTrue(auditRepository
                        .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)
                        .isEmpty());
            });

        } finally {

            org.mockito.Mockito.reset(auditRepository);

            transaction.executeWithoutResult(status -> {

                auditRepository.deleteAll(
                        auditRepository
                                .findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)
                );

                auditRepository.flush();

                ticketRepository.deleteById(ticketId);
                ticketRepository.flush();

                customerRepository.deleteById(customerId);
                customerRepository.flush();
            });
        }
    }

}
