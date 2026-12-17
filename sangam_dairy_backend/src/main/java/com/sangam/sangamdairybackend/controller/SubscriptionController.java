package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Subscription;
import com.sangam.sangamdairybackend.service.CustomerSubscriptionService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {

    private final CustomerSubscriptionService subscriptionService;

    public SubscriptionController(
            CustomerSubscriptionService subscriptionService) {

        this.subscriptionService = subscriptionService;
    }

    @GetMapping
    public ResponseEntity<List<Subscription>> getSubscriptions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(subscriptionService.getSubscriptions(
                        jwt,
                        customerKey
                ));
    }

    @GetMapping("/{customerKey}")
    public ResponseEntity<List<Subscription>> getSubscriptionsByKey(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String customerKey) {

        return getSubscriptions(jwt, customerKey);
    }

    @PostMapping
    public ResponseEntity<Subscription> createSubscription(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateSubscriptionRequest request) {

        Subscription subscription =
                subscriptionService.createSubscription(
                        jwt,
                        request.customerKey(),
                        request.productId(),
                        request.packSize(),
                        request.quantity(),
                        request.frequency(),
                        request.startDate()
                );

        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(subscription);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Subscription> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequest request) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(subscriptionService.updateStatus(
                        jwt,
                        id,
                        request.status()
                ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelSubscription(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        subscriptionService.cancelSubscription(jwt, id);

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    public record CreateSubscriptionRequest(

            @Size(max = 255)
            String customerKey,

            @NotNull
            @Positive
            Long productId,

            @NotBlank
            @Size(max = 255)
            String packSize,

            @NotNull
            @Min(1)
            @Max(100)
            Integer quantity,

            @NotBlank
            @Pattern(regexp = "DAILY|ALTERNATE|WEEKLY")
            String frequency,

            @NotNull
            LocalDateTime startDate

    ) {}

    public record UpdateStatusRequest(

            @NotBlank
            @Pattern(regexp = "ACTIVE|PAUSED|CANCELLED")
            String status

    ) {}
}