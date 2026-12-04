package com.sangam.sangamdairybackend.dto;

import java.time.Instant;

public record SupportTicketResponse(
        Long id,
        String customerKey,
        String customerName,
        String customerEmail,
        String category,
        String subject,
        String description,
        String status,
        Long assignedAdminId,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt
) {
}
