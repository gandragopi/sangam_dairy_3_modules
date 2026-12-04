package com.sangam.sangamdairybackend.dto;

import java.util.List;

public record SupportTicketPageResponse(
        List<SupportTicketResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}