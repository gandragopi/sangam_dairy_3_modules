package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.dto.*;
import com.sangam.sangamdairybackend.entity.*;
import com.sangam.sangamdairybackend.repository.*;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class SupportManagementService {

    private static final ZoneId SUPPORT_BUSINESS_ZONE =
            ZoneId.of("Asia/Kolkata");

    private final SupportTicketRepository ticketRepository;
    private final SupportMessageRepository messageRepository;
    private final SupportTicketAuditRepository auditRepository;
    private final CustomerRepository customerRepository;

    public SupportManagementService(
            SupportTicketRepository ticketRepository,
            SupportMessageRepository messageRepository,
            SupportTicketAuditRepository auditRepository,
            CustomerRepository customerRepository
    ) {
        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.auditRepository = auditRepository;
        this.customerRepository = customerRepository;
    }

    // ---------------------------------------------------------
    // 1. TICKET LIST WITH FILTERS AND PAGINATION
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public SupportTicketPageResponse getTickets(
            Long ticketId,
            String search,
            String status,
            Long assignedAdminId,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size
    ) {
        validatePagination(page, size);

        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw badRequest("fromDate cannot be after toDate.");
        }

        final Instant fromInstant = fromDate == null
                ? null
                : fromDate.atStartOfDay(SUPPORT_BUSINESS_ZONE).toInstant();

        final Instant toInstant = toDate == null
                ? null
                : toDate.plusDays(1).atStartOfDay(SUPPORT_BUSINESS_ZONE).toInstant();

        List<String> matchingCustomerIds = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            String term = search.trim();

            matchingCustomerIds = customerRepository
                    .findByNameContainingIgnoreCaseOrEmailContainingIgnoreCase(
                            term, term
                    )
                    .stream()
                    .map(Customer::getId)
                    .toList();
        }

        final List<String> customerIdsForFilter = matchingCustomerIds;
        Specification<SupportTicket> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Do not expose legacy tickets without reliable customer links.
            predicates.add(cb.isNotNull(root.get("customerId")));

            if (ticketId != null) {
                predicates.add(cb.equal(root.get("id"), ticketId));
            }

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";

                Predicate customerKeyMatch = cb.like(
                        cb.lower(root.get("customerId")), pattern
                );

                Predicate customerIdMatch = customerIdsForFilter.isEmpty()
                        ? cb.disjunction()
                        : root.get("customerId").in(customerIdsForFilter);

                predicates.add(cb.or(customerKeyMatch, customerIdMatch));
            }

            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(
                        cb.upper(root.get("status")),
                        status.trim().toUpperCase(Locale.ROOT)
                ));
            }

            if (assignedAdminId != null) {
                predicates.add(cb.equal(
                        root.get("assignedAdminId"), assignedAdminId
                ));
            }

            if (fromInstant != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.<Instant>get("createdAt"), fromInstant
                ));
            }

            if (toInstant != null) {
                predicates.add(cb.lessThan(
                        root.<Instant>get("createdAt"), toInstant
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<SupportTicket> result =
                ticketRepository.findAll(specification, pageable);

        List<SupportTicketResponse> content = result.getContent()
                .stream()
                .map(this::toTicketResponse)
                .toList();

        return new SupportTicketPageResponse(
                content,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    // ---------------------------------------------------------
    // 2. TICKET DETAILS
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public SupportTicketResponse getTicket(Long ticketId) {
        return toTicketResponse(findLinkedTicket(ticketId));
    }

    // ---------------------------------------------------------
    // 3. TICKET MESSAGE HISTORY
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public List<SupportMessageResponse> getMessages(Long ticketId) {
        SupportTicket ticket = findLinkedTicket(ticketId);

        return messageRepository
                .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                        ticketId,
                        ticket.getCustomerId()
                )
                .stream()
                .map(this::toMessageResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // 4. ADMIN REPLY
    // ---------------------------------------------------------

    public SupportMessageResponse reply(
            Long ticketId,
            SupportReplyRequest request
    ) {
        SupportTicket ticket = findLinkedTicketForUpdate(ticketId);

        if (request == null
                || request.adminId() == null
                || request.adminId() <= 0
                || request.message() == null
                || request.message().isBlank()
                || request.message().length() > 5000
                || request.message().codePoints().anyMatch(cp ->
                        Character.isISOControl(cp)
                        && cp != '\n'
                        && cp != '\r'
                        && cp != '\t'
                )) {
            throw badRequest("Invalid support reply.");
        }

        if ("CLOSED".equalsIgnoreCase(ticket.getStatus())) {
            throw badRequest("Cannot reply to a CLOSED ticket.");
        }

        SupportMessage message = new SupportMessage();
        message.setTicketId(ticketId);
        message.setCustomerKey(ticket.getCustomerId());
        message.setCustomerId(ticket.getCustomerId());
        message.setSender("ADMIN");
        message.setSenderAdminId(request.adminId());
        message.setMessage(request.message().trim());
        message.setCreatedAt(Instant.now());

        ticket.setUpdatedAt(Instant.now());
        ticketRepository.save(ticket);

        SupportMessage saved = messageRepository.save(message);

        return toMessageResponse(saved);
    }

    // ---------------------------------------------------------
    // 5. STATUS UPDATE + AUDIT
    // ---------------------------------------------------------

    public SupportTicketResponse updateStatus(
            Long ticketId,
            SupportStatusRequest request
    ) {
        SupportTicket ticket = findLinkedTicketForUpdate(ticketId);

        String oldStatus = normalizeStatus(ticket.getStatus());
        String newStatus = normalizeStatus(request.status());

        if (!List.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED")
                .contains(newStatus)) {
            throw badRequest("Invalid ticket status: " + request.status());
        }

        boolean allowed =
                ("OPEN".equals(oldStatus) && "IN_PROGRESS".equals(newStatus))
                || ("IN_PROGRESS".equals(oldStatus) && "RESOLVED".equals(newStatus))
                || ("RESOLVED".equals(oldStatus) && "CLOSED".equals(newStatus))
                || ("RESOLVED".equals(oldStatus) && "IN_PROGRESS".equals(newStatus));

        if (!allowed) {
            throw badRequest(
                    "Invalid status transition: " + oldStatus + " -> " + newStatus
            );
        }

        ticket.setStatus(newStatus);

        if ("RESOLVED".equals(newStatus)) {
            ticket.setResolvedAt(Instant.now());
        } else if ("IN_PROGRESS".equals(newStatus)) {
            ticket.setResolvedAt(null);
        }

        if ("CLOSED".equals(newStatus)) {
            ticket.setClosedAt(Instant.now());
        }

        SupportTicket saved = ticketRepository.save(ticket);

        saveAudit(
                ticketId,
                "STATUS_CHANGED",
                request.updatedByAdminId(),
                oldStatus,
                newStatus
        );

        return toTicketResponse(saved);
    }

    // ---------------------------------------------------------
    // 6. ASSIGNMENT + AUDIT
    // ---------------------------------------------------------

    public SupportTicketResponse assignTicket(
            Long ticketId,
            SupportAssignmentRequest request
    ) {
        SupportTicket ticket = findLinkedTicketForUpdate(ticketId);

        if ("CLOSED".equalsIgnoreCase(ticket.getStatus())) {
            throw badRequest("Cannot assign a CLOSED ticket.");
        }

        Long previousAdminId = ticket.getAssignedAdminId();

        ticket.setAssignedAdminId(request.assignedAdminId());

        SupportTicket saved = ticketRepository.save(ticket);

        saveAudit(
                ticketId,
                "ASSIGNED",
                request.assignedByAdminId(),
                previousAdminId == null ? null : previousAdminId.toString(),
                request.assignedAdminId().toString()
        );

        return toTicketResponse(saved);
    }

    // ---------------------------------------------------------
    // 7. SUPPORT SUMMARY
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public SupportSummaryResponse getSummary() {
        Specification<SupportTicket> linked =
                (root, query, cb) -> cb.isNotNull(root.get("customerId"));

        long total = ticketRepository.count(linked);

        long open = countByStatus("OPEN");
        long inProgress = countByStatus("IN_PROGRESS");
        long resolved = countByStatus("RESOLVED");
        long closed = countByStatus("CLOSED");

        long assigned = ticketRepository.count(linked.and(
                (root, query, cb) -> cb.isNotNull(root.get("assignedAdminId"))
        ));

        long unassigned = ticketRepository.count(linked.and(
                (root, query, cb) -> cb.isNull(root.get("assignedAdminId"))
        ));

        return new SupportSummaryResponse(
                total,
                open,
                inProgress,
                resolved,
                closed,
                assigned,
                unassigned
        );
    }

    // ---------------------------------------------------------
    // 8. CUSTOMER TICKET HISTORY
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public SupportTicketPageResponse getCustomerTickets(
            String customerKey,
            int page,
            int size
    ) {
        validatePagination(page, size);

        if (customerKey == null || customerKey.isBlank()) {
            throw badRequest("Customer key is required.");
        }

        if (!customerRepository.existsById(customerKey)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Customer not found."
            );
        }

        Specification<SupportTicket> specification = (root, query, cb) ->
                cb.and(
                        cb.equal(root.get("customerId"), customerKey),
                        cb.isNotNull(root.get("customerId"))
                );

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<SupportTicket> result =
                ticketRepository.findAll(specification, pageable);

        List<SupportTicketResponse> content = result.getContent()
                .stream()
                .map(this::toTicketResponse)
                .toList();

        return new SupportTicketPageResponse(
                content,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    // ---------------------------------------------------------
    // INTERNAL HELPERS
    // ---------------------------------------------------------

    private SupportTicket findLinkedTicket(Long ticketId) {
        SupportTicket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Support ticket not found."
                ));

        if (ticket.getCustomerId() == null
                || ticket.getCustomerId().isBlank()
                || !ticket.getCustomerId().equals(ticket.getCustomerKey())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Support ticket not found."
            );
        }

        return ticket;
    }

    private SupportTicketResponse toTicketResponse(SupportTicket ticket) {
        String customerName = null;
        String customerEmail = null;

        if (ticket.getCustomerId() != null) {
            Customer customer = customerRepository
                    .findById(ticket.getCustomerId())
                    .orElse(null);

            if (customer != null) {
                customerName = customer.getName();
                customerEmail = customer.getEmail();
            }
        }

        return new SupportTicketResponse(
                ticket.getId(),
                ticket.getCustomerKey(),
                customerName,
                customerEmail,
                ticket.getCategory(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getAssignedAdminId(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getResolvedAt(),
                ticket.getClosedAt()
        );
    }

    private SupportMessageResponse toMessageResponse(SupportMessage message) {
        return new SupportMessageResponse(
                message.getId(),
                message.getTicketId(),
                message.getCustomerKey(),
                message.getSender(),
                message.getSenderAdminId(),
                message.getMessage(),
                message.getCreatedAt()
        );
    }

    private void saveAudit(
            Long ticketId,
            String action,
            Long actorAdminId,
            String oldValue,
            String newValue
    ) {
        SupportTicketAudit audit = new SupportTicketAudit();
        audit.setTicketId(ticketId);
        audit.setAction(action);
        audit.setActorAdminId(actorAdminId);
        audit.setOldValue(oldValue);
        audit.setNewValue(newValue);

        auditRepository.save(audit);
    }

    private long countByStatus(String status) {
        return ticketRepository.count((root, query, cb) ->
                cb.and(
                        cb.isNotNull(root.get("customerId")),
                        cb.equal(cb.upper(root.get("status")), status)
                )
        );
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            throw badRequest("Ticket status is required.");
        }
        return status.trim().toUpperCase(Locale.ROOT);
    }

    private void validatePagination(int page, int size) {
        if (page < 0) {
            throw badRequest("Page must be zero or greater.");
        }
        if (size < 1 || size > 100) {
            throw badRequest("Page size must be between 1 and 100.");
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private SupportTicket findLinkedTicketForUpdate(Long ticketId) {

        if (ticketId == null || ticketId <= 0) {
            throw badRequest("Invalid ticket ID.");
        }

        SupportTicket ticket = ticketRepository
                .findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Support ticket not found."
                ));

        if (ticket.getCustomerId() == null
                || ticket.getCustomerId().isBlank()
                || !ticket.getCustomerId().equals(
                        ticket.getCustomerKey()
                )) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Support ticket not found."
            );
        }

        return ticket;
    }

}
