package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.SupportAssignmentRequest;
import com.sangam.sangamdairybackend.dto.SupportReplyRequest;
import com.sangam.sangamdairybackend.dto.SupportStatusRequest;
import com.sangam.sangamdairybackend.entity.SupportTicket;
import com.sangam.sangamdairybackend.entity.SupportTicketAudit;
import com.sangam.sangamdairybackend.entity.SupportMessage;
import com.sangam.sangamdairybackend.repository.SupportTicketRepository;
import com.sangam.sangamdairybackend.repository.SupportMessageRepository;
import com.sangam.sangamdairybackend.repository.SupportTicketAuditRepository;
import com.sangam.sangamdairybackend.repository.CustomerRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupportManagementServiceTest {

    @Mock
    private SupportTicketRepository ticketRepository;

    @Mock
    private SupportMessageRepository messageRepository;

    @Mock
    private SupportTicketAuditRepository auditRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private SupportManagementService service;

    private SupportTicket ticket;

    @BeforeEach
    void setUp() {
        ticket = new SupportTicket();
        ticket.setId(101L);
        ticket.setCustomerKey("CUST-101");
        ticket.setCustomerId("CUST-101");
        ticket.setCategory("ORDER");
        ticket.setSubject("Order issue");
        ticket.setDescription("Test description");
        ticket.setStatus("OPEN");
    }

    @Test
    void changesOpenTicketToInProgressAndCreatesAudit() {
        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(SupportTicket.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        service.updateStatus(
            101L,
            new SupportStatusRequest("IN_PROGRESS", 10L)
        );

        assertEquals("IN_PROGRESS", ticket.getStatus());
        assertNull(ticket.getResolvedAt());

        ArgumentCaptor<SupportTicketAudit> captor =
            ArgumentCaptor.forClass(SupportTicketAudit.class);

        verify(auditRepository).save(captor.capture());

        SupportTicketAudit audit = captor.getValue();
        assertEquals(101L, audit.getTicketId());
        assertEquals("STATUS_CHANGED", audit.getAction());
        assertEquals(10L, audit.getActorAdminId());
        assertEquals("OPEN", audit.getOldValue());
        assertEquals("IN_PROGRESS", audit.getNewValue());
    }

    @Test
    void changesInProgressToResolvedAndSetsResolvedTime() {
        ticket.setStatus("IN_PROGRESS");

        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(SupportTicket.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        service.updateStatus(
            101L,
            new SupportStatusRequest("RESOLVED", 10L)
        );

        assertEquals("RESOLVED", ticket.getStatus());
        assertNotNull(ticket.getResolvedAt());
        assertNull(ticket.getClosedAt());

        verify(auditRepository).save(any(SupportTicketAudit.class));
    }

    @Test
    void changesResolvedToClosedAndSetsClosedTime() {
        ticket.setStatus("RESOLVED");

        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(SupportTicket.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        service.updateStatus(
            101L,
            new SupportStatusRequest("CLOSED", 10L)
        );

        assertEquals("CLOSED", ticket.getStatus());
        assertNotNull(ticket.getClosedAt());

        verify(auditRepository).save(any(SupportTicketAudit.class));
    }

    @Test
    void rejectsInvalidStatusTransition() {
        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.updateStatus(
                101L,
                new SupportStatusRequest("CLOSED", 10L)
            )
        );

        assertEquals("OPEN", ticket.getStatus());
        verify(ticketRepository, never()).save(any(SupportTicket.class));
        verify(auditRepository, never()).save(any(SupportTicketAudit.class));
    }

    @Test
    void rejectsReplyToClosedTicket() {
        ticket.setStatus("CLOSED");

        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.reply(
                101L,
                new SupportReplyRequest(10L, "Please help")
            )
        );

        verify(messageRepository, never()).save(any(SupportMessage.class));
    }

    @Test
    void rejectsAssignmentToClosedTicket() {
        ticket.setStatus("CLOSED");

        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.assignTicket(
                101L,
                new SupportAssignmentRequest(20L, 10L)
            )
        );

        verify(ticketRepository, never()).save(any(SupportTicket.class));
        verify(auditRepository, never()).save(any(SupportTicketAudit.class));
    }

    @Test
    void assignsTicketAndCreatesAudit() {
        ticket.setAssignedAdminId(5L);

        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(SupportTicket.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        service.assignTicket(
            101L,
            new SupportAssignmentRequest(20L, 10L)
        );

        assertEquals(20L, ticket.getAssignedAdminId());

        ArgumentCaptor<SupportTicketAudit> captor =
            ArgumentCaptor.forClass(SupportTicketAudit.class);

        verify(auditRepository).save(captor.capture());

        SupportTicketAudit audit = captor.getValue();
        assertEquals(101L, audit.getTicketId());
        assertEquals("ASSIGNED", audit.getAction());
        assertEquals(10L, audit.getActorAdminId());
        assertEquals("5", audit.getOldValue());
        assertEquals("20", audit.getNewValue());
    }

    @Test
    void rejectsNegativeTicketPage() {
        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.getTickets(
                null, null, null, null, null, null, -1, 20
            )
        );

        verify(ticketRepository, never()).findAll(
            any(org.springframework.data.jpa.domain.Specification.class),
            any(org.springframework.data.domain.Pageable.class)
        );
    }

    @Test
    void rejectsTicketPageSizeAbove100() {
        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.getTickets(
                null, null, null, null, null, null, 0, 101
            )
        );
    }

    @Test
    void rejectsFromDateAfterToDate() {
        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.getTickets(
                null, null, null, null,
                java.time.LocalDate.of(2026, 12, 15),
                java.time.LocalDate.of(2026, 12, 14),
                0, 20
            )
        );
    }

    @Test
    void rejectsCustomerHistoryWhenCustomerDoesNotExist() {
        when(customerRepository.existsById("CUST-MISSING"))
            .thenReturn(false);

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.getCustomerTickets("CUST-MISSING", 0, 20)
        );

        verify(ticketRepository, never()).findAll(
            any(org.springframework.data.jpa.domain.Specification.class),
            any(org.springframework.data.domain.Pageable.class)
        );
    }

    @Test
    void rejectsMissingTicketForMessageHistory() {
        when(ticketRepository.findById(999L))
            .thenReturn(Optional.empty());

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.getMessages(999L)
        );

        verify(messageRepository, never())
            .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(anyLong(), anyString());
    }

    @Test
    void rejectsLegacyTicketWithoutCustomerKey() {
        ticket.setCustomerKey(null);
        ticket.setCustomerId(null);

        when(ticketRepository.findById(101L))
            .thenReturn(Optional.of(ticket));

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.getMessages(101L)
        );

        verify(messageRepository, never())
            .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(anyLong(), anyString());
    }

    @Test
    void savesAdminReplyWithTrimmedMessageAndCorrectCustomer() {
        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));

        when(messageRepository.save(any(SupportMessage.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        service.reply(
            101L,
            new SupportReplyRequest(10L, "  We are checking your issue.  ")
        );

        ArgumentCaptor<SupportMessage> captor =
            ArgumentCaptor.forClass(SupportMessage.class);

        verify(messageRepository).save(captor.capture());

        SupportMessage saved = captor.getValue();

        assertEquals(101L, saved.getTicketId());
        assertEquals("CUST-101", saved.getCustomerKey());
        assertEquals("CUST-101", saved.getCustomerId());
        assertNotNull(ticket.getUpdatedAt());
        verify(ticketRepository).save(ticket);
        assertEquals("ADMIN", saved.getSender());
        assertEquals(10L, saved.getSenderAdminId());
        assertEquals("We are checking your issue.", saved.getMessage());
    }

    @Test
    void rejectsBlankAdminReply() {
        when(ticketRepository.findByIdForUpdate(101L))
            .thenReturn(Optional.of(ticket));

        assertThrows(
            org.springframework.web.server.ResponseStatusException.class,
            () -> service.reply(
                101L,
                new SupportReplyRequest(10L, "   ")
            )
        );

        verify(messageRepository, never()).save(any(SupportMessage.class));
    }

    @Test
    void returnsCustomerTicketHistoryWithPagination() {
        com.sangam.sangamdairybackend.entity.Customer customer =
            new com.sangam.sangamdairybackend.entity.Customer();
        customer.setId("CUST-101");
        customer.setName("Test Customer");
        customer.setEmail("test@example.com");

        when(customerRepository.existsById("CUST-101"))
            .thenReturn(true);

        org.springframework.data.domain.Page<SupportTicket> page =
            new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(ticket),
                org.springframework.data.domain.PageRequest.of(0, 20),
                1
            );

        when(ticketRepository.findAll(
            any(org.springframework.data.jpa.domain.Specification.class),
            any(org.springframework.data.domain.Pageable.class)
        )).thenReturn(page);

        when(customerRepository.findById("CUST-101"))
            .thenReturn(Optional.of(customer));

        var result = service.getCustomerTickets("CUST-101", 0, 20);

        assertEquals(1, result.content().size());
        assertEquals(0, result.page());
        assertEquals(20, result.size());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());
        assertEquals("CUST-101", result.content().get(0).customerKey());
        assertEquals("Test Customer", result.content().get(0).customerName());
    }

    @Test
    void retrievesMessagesUsingVerifiedTicketOwnership() {

        when(ticketRepository.findById(101L))
                .thenReturn(Optional.of(ticket));

        SupportMessage validMessage = new SupportMessage();

        validMessage.setId(1L);
        validMessage.setTicketId(101L);
        validMessage.setCustomerKey("CUST-101");
        validMessage.setCustomerId("CUST-101");
        validMessage.setSender("CUSTOMER");
        validMessage.setMessage("Valid message");

        when(messageRepository
                .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                        101L,
                        "CUST-101"
                ))
                .thenReturn(java.util.List.of(validMessage));

        var result = service.getMessages(101L);

        assertEquals(1, result.size());
        assertEquals("CUST-101", result.get(0).customerKey());
        assertEquals("Valid message", result.get(0).message());

        verify(messageRepository)
                .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                        101L,
                        "CUST-101"
                );

        verify(messageRepository, never())
                .findByTicketIdOrderByCreatedAtAscIdAsc(anyLong());
    }

    @Test
    void returnsSupportSummaryCounts() {
        when(ticketRepository.count(any(
            org.springframework.data.jpa.domain.Specification.class
        ))).thenReturn(10L, 4L, 2L, 3L, 1L, 6L, 4L);

        var result = service.getSummary();

        assertEquals(10L, result.totalTickets());
        assertEquals(4L, result.openTickets());
        assertEquals(2L, result.inProgressTickets());
        assertEquals(3L, result.resolvedTickets());
        assertEquals(1L, result.closedTickets());
        assertEquals(6L, result.assignedTickets());
        assertEquals(4L, result.unassignedTickets());
    }

    @Test
    void rejectsOversizedAdminReply() {

        when(ticketRepository.findByIdForUpdate(101L))
                .thenReturn(Optional.of(ticket));

        var exception = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.reply(
                        101L,
                        new SupportReplyRequest(
                                10L,
                                "A".repeat(5001)
                        )
                )
        );

        assertEquals(400, exception.getStatusCode().value());

        verify(messageRepository, never())
                .save(any(SupportMessage.class));
    }

    @Test
    void rejectsInvalidAdminIdForReply() {

        when(ticketRepository.findByIdForUpdate(101L))
                .thenReturn(Optional.of(ticket));

        var exception = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.reply(
                        101L,
                        new SupportReplyRequest(
                                0L,
                                "Test reply"
                        )
                )
        );

        assertEquals(400, exception.getStatusCode().value());

        verify(messageRepository, never())
                .save(any(SupportMessage.class));
    }

    @Test
    void rejectsReplyToUnownedHistoricalTicket() {

        ticket.setCustomerId(null);

        when(ticketRepository.findByIdForUpdate(101L))
                .thenReturn(Optional.of(ticket));

        var exception = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.reply(
                        101L,
                        new SupportReplyRequest(
                                10L,
                                "Test reply"
                        )
                )
        );

        assertEquals(404, exception.getStatusCode().value());

        verify(messageRepository, never())
                .save(any(SupportMessage.class));
    }

    @Test
    void rejectsTicketWithInconsistentCustomerOwnership() {

        ticket.setCustomerId("CUST-202");

        when(ticketRepository.findById(101L))
                .thenReturn(Optional.of(ticket));

        var exception = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.getMessages(101L)
        );

        assertEquals(404, exception.getStatusCode().value());

        verifyNoInteractions(messageRepository);
    }

}
