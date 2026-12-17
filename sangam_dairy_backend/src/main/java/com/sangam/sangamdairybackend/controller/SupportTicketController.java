package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.SupportTicket;
import com.sangam.sangamdairybackend.entity.SupportMessage;
import com.sangam.sangamdairybackend.service.CustomerSupportService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/support/tickets")
public class SupportTicketController {

    private final CustomerSupportService supportService;

    public SupportTicketController(
            CustomerSupportService supportService) {

        this.supportService = supportService;
    }

    @GetMapping
    public ResponseEntity<List<SupportTicket>> getTickets(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(supportService.getTickets(
                        jwt,
                        customerKey
                ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SupportTicket> getTicket(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(supportService.getTicket(jwt, id));
    }

    @PostMapping
    public ResponseEntity<SupportTicket> createTicket(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateTicketRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(supportService.createTicket(
                        jwt,
                        request.customerKey(),
                        request.category(),
                        request.subject(),
                        request.description()
                ));
    }

    @GetMapping("/{id}/messages")
    public ResponseEntity<List<SupportMessage>> getMessages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(supportService.getTicketMessages(
                        jwt,
                        id
                ));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SupportMessage> sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody MessageRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(supportService.sendTicketMessage(
                        jwt,
                        id,
                        request.message()
                ));
    }

    public record CreateTicketRequest(

            @Size(max = 255)
            String customerKey,

            @NotBlank
            @Size(max = 255)
            String category,

            @NotBlank
            @Size(max = 255)
            String subject,

            @NotBlank
            @Size(max = 5000)
            String description
    ) {
    }

    public record MessageRequest(

            @NotBlank
            @Size(max = 5000)
            String message
    ) {
    }
}
