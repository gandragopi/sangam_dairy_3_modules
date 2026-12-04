package com.sangam.sangamdairybackend.dto;

import java.util.List;

public record SupportMessagePageResponse(
        List<SupportMessageResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
