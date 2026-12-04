package com.sangam.sangamdairybackend.dto;

import java.time.Instant;

public record SupportMessageResponse(
        Long id,
        Long ticketId,
        String customerKey,
        String sender,
        Long senderAdminId,
        String message,
        Instant createdAt
) {
}
