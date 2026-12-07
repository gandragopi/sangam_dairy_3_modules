
package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.dto.*;
import com.sangam.sangamdairybackend.service.SupportManagementService;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/internal/support")
public class InternalSupportController {

    private final SupportManagementService supportManagementService;

    public InternalSupportController(
            SupportManagementService supportManagementService
    ) {
        this.supportManagementService = supportManagementService;
    }

    // 1. Ticket list with filters and pagination
    @GetMapping("/tickets")
    public SupportTicketPageResponse getTickets(
            @RequestParam(required = false) Long ticketId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long assignedAdminId,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate,

            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return supportManagementService.getTickets(
                ticketId,
                search,
                status,
                assignedAdminId,
                fromDate,
                toDate,
                page,
                size
        );
    }

    // 2. Ticket details
    @GetMapping("/tickets/{id}")
    public SupportTicketResponse getTicket(
            @PathVariable("id") Long ticketId
    ) {
        return supportManagementService.getTicket(ticketId);
    }

    // 3. Ticket message history with pagination
    @GetMapping("/tickets/{id}/messages")
    public SupportMessagePageResponse getMessages(
            @PathVariable("id") Long ticketId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return supportManagementService.getMessages(ticketId, page, size);
    }

    // 4. Admin reply
    @PostMapping("/tickets/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportMessageResponse reply(
            @PathVariable("id") Long ticketId,
            @Valid @RequestBody SupportReplyRequest request
    ) {
        return supportManagementService.reply(ticketId, request);
    }

    // 5. Update ticket status
    @PatchMapping("/tickets/{id}/status")
    public SupportTicketResponse updateStatus(
            @PathVariable("id") Long ticketId,
            @Valid @RequestBody SupportStatusRequest request
    ) {
        return supportManagementService.updateStatus(ticketId, request);
    }

    // 6. Assign ticket
    @PatchMapping("/tickets/{id}/assign")
    public SupportTicketResponse assignTicket(
            @PathVariable("id") Long ticketId,
            @Valid @RequestBody SupportAssignmentRequest request
    ) {
        return supportManagementService.assignTicket(ticketId, request);
    }

    // 7. Support dashboard summary
    @GetMapping("/summary")
    public SupportSummaryResponse getSummary() {
        return supportManagementService.getSummary();
    }

    // 8. Customer ticket history
    @GetMapping("/customers/{customerKey}/tickets")
    public SupportTicketPageResponse getCustomerTickets(
            @PathVariable String customerKey,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return supportManagementService.getCustomerTickets(
                customerKey,
                page,
                size
        );
    }
}
