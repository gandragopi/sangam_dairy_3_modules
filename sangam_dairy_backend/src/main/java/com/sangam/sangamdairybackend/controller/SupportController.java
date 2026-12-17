package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.SupportMessage;
import com.sangam.sangamdairybackend.service.CustomerSupportService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/support")
public class SupportController {

    private final CustomerSupportService supportService;

    public SupportController(
            CustomerSupportService supportService) {

        this.supportService = supportService;
    }

    @GetMapping("/chat")
    public ResponseEntity<List<SupportMessage>> getOwnMessages(
            @AuthenticationPrincipal Jwt jwt) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(supportService.getChat(jwt, null));
    }

    @GetMapping("/chat/{customerKey}")
    public ResponseEntity<List<SupportMessage>> getMessages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(supportService.getChat(jwt, customerKey));
    }

    @PostMapping("/chat")
    public ResponseEntity<SupportMessage> sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChatRequest request) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(supportService.sendChatMessage(
                        jwt,
                        request.customerKey(),
                        request.message()
                ));
    }

    public record ChatRequest(

            @Size(max = 255)
            String customerKey,

            @NotBlank
            @Size(max = 5000)
            String message
    ) {
    }
}
