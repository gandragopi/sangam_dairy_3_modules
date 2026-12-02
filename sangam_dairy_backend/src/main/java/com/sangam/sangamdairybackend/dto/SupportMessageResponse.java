package com.sangam.sangamdairybackend.dto;

import java.time.LocalDateTime;

public record SupportMessageResponse(
        Long id,
        Long ticketId,
        String customerKey,
        String sender,
        Long senderAdminId,
        String message,
        LocalDateTime createdAt
) {
}