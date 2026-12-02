package com.sangam.sangamdairybackend.dto;

import java.time.LocalDateTime;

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
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime resolvedAt,
        LocalDateTime closedAt
) {
}