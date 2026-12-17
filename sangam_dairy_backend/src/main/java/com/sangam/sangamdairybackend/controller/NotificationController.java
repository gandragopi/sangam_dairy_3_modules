package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Notification;
import com.sangam.sangamdairybackend.service.CustomerNotificationService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final CustomerNotificationService notificationService;

    public NotificationController(
            CustomerNotificationService notificationService) {

        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<List<Notification>> getNotifications(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String customerKey) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notificationService.getNotifications(
                        jwt,
                        customerKey
                ));
    }

    @GetMapping("/{customerKey}")
    public ResponseEntity<List<Notification>> getNotificationsByKey(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String customerKey) {

        return getNotifications(jwt, customerKey);
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<Notification> markAsRead(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(notificationService.markAsRead(
                        jwt,
                        id
                ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNotification(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        notificationService.deleteNotification(jwt, id);

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }
}