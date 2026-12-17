package com.sangam.sangamdairybackend.service;

import com.sangam.sangamdairybackend.entity.SupportTicket;
import com.sangam.sangamdairybackend.entity.SupportMessage;
import com.sangam.sangamdairybackend.repository.SupportTicketRepository;
import com.sangam.sangamdairybackend.repository.SupportMessageRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CustomerSupportService {

    private static final List<String> ACTIVE_STATUSES =
            List.of("OPEN", "IN_PROGRESS");

    private static final int MAX_MESSAGE_LENGTH = 5000;
    private static final int MAX_SUBJECT_LENGTH = 255;
    private static final int MAX_CATEGORY_LENGTH = 255;

    private final SupportTicketRepository ticketRepository;

    private final SupportMessageRepository messageRepository;

    private final CustomerOwnershipService ownershipService;

    private final CustomerMutationSecurityService mutationSecurityService;

    public CustomerSupportService(
            SupportTicketRepository ticketRepository,
            SupportMessageRepository messageRepository,
            CustomerOwnershipService ownershipService,
            CustomerMutationSecurityService mutationSecurityService) {

        this.ticketRepository = ticketRepository;
        this.messageRepository = messageRepository;
        this.ownershipService = ownershipService;
        this.mutationSecurityService = mutationSecurityService;
    }

    @Transactional(readOnly = true)
    public List<SupportTicket> getTickets(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return ticketRepository
                .findByCustomerIdOrderByIdDesc(customerId);
    }

    @Transactional(readOnly = true)
    public SupportTicket getTicket(
            Jwt jwt,
            Long ticketId) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        validateId(ticketId);

        return ticketRepository
                .findByIdAndCustomerId(
                        ticketId,
                        customerId
                )
                .orElseThrow(
                        CustomerSupportService::notFound
                );
    }

    @Transactional
    public SupportTicket createTicket(
            Jwt jwt,
            String requestedCustomerKey,
            String category,
            String subject,
            String description) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        mutationSecurityService
                .lockAuthenticatedCustomer(jwt);

        String validCategory =
                validateText(
                        category,
                        MAX_CATEGORY_LENGTH
                );

        String validSubject =
                validateText(
                        subject,
                        MAX_SUBJECT_LENGTH
                );

        String validDescription =
                validateText(
                        description,
                        MAX_MESSAGE_LENGTH
                );

        SupportTicket ticket = newTicket(
                customerId,
                validCategory,
                validSubject,
                validDescription
        );

        saveCustomerMessage(
                ticket,
                customerId,
                validDescription
        );

        return ticket;
    }

    @Transactional(readOnly = true)
    public List<SupportMessage> getTicketMessages(
            Jwt jwt,
            Long ticketId) {

        String customerId =
                ownershipService.requireCustomerId(jwt);

        validateId(ticketId);

        ticketRepository
                .findByIdAndCustomerId(
                        ticketId,
                        customerId
                )
                .orElseThrow(
                        CustomerSupportService::notFound
                );

        return messageRepository
                .findByTicketIdAndCustomerIdOrderByCreatedAtAscIdAsc(
                        ticketId,
                        customerId
                );
    }

    @Transactional
    public SupportMessage sendTicketMessage(
            Jwt jwt,
            Long ticketId,
            String message) {

        String customerId =
                mutationSecurityService
                        .lockAuthenticatedCustomer(jwt);

        validateId(ticketId);

        String validMessage =
                validateText(
                        message,
                        MAX_MESSAGE_LENGTH
                );

        SupportTicket ticket =
                ticketRepository
                        .findOwnedTicketForUpdate(
                                ticketId,
                                customerId
                        )
                        .orElseThrow(
                                CustomerSupportService::notFound
                        );

        requireActiveTicket(ticket);

        return saveCustomerMessage(
                ticket,
                customerId,
                validMessage
        );
    }

    @Transactional(readOnly = true)
    public List<SupportMessage> getChat(
            Jwt jwt,
            String requestedCustomerKey) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        return messageRepository
                .findByCustomerIdOrderByCreatedAtAscIdAsc(
                        customerId
                );
    }

    @Transactional
    public SupportMessage sendChatMessage(
            Jwt jwt,
            String requestedCustomerKey,
            String message) {

        String customerId =
                ownershipService.resolveCustomerKey(
                        jwt,
                        requestedCustomerKey
                );

        mutationSecurityService
                .lockAuthenticatedCustomer(jwt);

        String validMessage =
                validateText(
                        message,
                        MAX_MESSAGE_LENGTH
                );

        SupportTicket ticket =
                ticketRepository
                        .findLatestActiveTicketIds(
                                customerId,
                                ACTIVE_STATUSES,
                                org.springframework.data.domain.PageRequest.of(0, 1)
                        )
                        .stream()
                        .findFirst()
                        .flatMap(ticketId ->
                                ticketRepository
                                        .findOwnedTicketForUpdate(
                                                ticketId,
                                                customerId
                                        )
                        )
                        .filter(existing ->
                                ACTIVE_STATUSES.contains(
                                        existing.getStatus()
                                )
                        )
                        .orElseGet(() ->
                                newTicket(
                                        customerId,
                                        "GENERAL",
                                        "Customer support chat",
                                        validMessage
                                )
                        );

        return saveCustomerMessage(
                ticket,
                customerId,
                validMessage
        );
    }

    private SupportTicket newTicket(
            String customerId,
            String category,
            String subject,
            String description) {

        SupportTicket ticket = new SupportTicket();

        ticket.setCustomerId(customerId);
        ticket.setCustomerKey(customerId);
        ticket.setCategory(category);
        ticket.setSubject(subject);
        ticket.setDescription(description);
        ticket.setStatus("OPEN");
        ticket.setAssignedAdminId(null);

        return ticketRepository.saveAndFlush(ticket);
    }

    private SupportMessage saveCustomerMessage(
            SupportTicket ticket,
            String customerId,
            String message) {

        SupportMessage supportMessage =
                new SupportMessage();

        supportMessage.setCustomerId(customerId);
        supportMessage.setCustomerKey(customerId);
        supportMessage.setTicketId(ticket.getId());
        supportMessage.setMessage(message);
        supportMessage.setSender("CUSTOMER");
        supportMessage.setSenderAdminId(null);

        ticket.setUpdatedAt(java.time.Instant.now());
        ticketRepository.saveAndFlush(ticket);

        return messageRepository.saveAndFlush(
                supportMessage
        );
    }

    private static void requireActiveTicket(
            SupportTicket ticket) {

        if (!ACTIVE_STATUSES.contains(
                ticket.getStatus()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ticket is not open for messages."
            );
        }
    }

    private static String validateText(
            String value,
            int maxLength) {

        if (value == null
                || value.isBlank()
                || value.length() > maxLength
                || value.codePoints().anyMatch(cp ->
                        Character.isISOControl(cp)
                        && cp != '\n'
                        && cp != '\r'
                        && cp != '\t'
                )) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid support request."
            );
        }

        return value.strip();
    }

    private static void validateId(Long id) {

        if (id == null || id <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid ticket ID."
            );
        }
    }

    private static ResponseStatusException notFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Support ticket not found."
        );
    }
}
